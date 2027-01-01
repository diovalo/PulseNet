// Compares important queries with and without the read-path indexes (V3 and V4).
//
//   node benchmarks/query-plans.mjs
//
// Needs the running benchmark environment. The indexes are dropped inside a transaction that is
// rolled back, so the database is unchanged afterwards. Every variant runs seven times; the first
// two runs only warm the cache, and the median of the other five is reported.
import { spawnSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';

const CONTAINER = process.env.PG_CONTAINER ?? 'pulsenet-bench-postgres-1';
const RUNS = 7;
const WARMUP_RUNS = 2;

function psql(sql) {
  const result = spawnSync(
    'docker',
    ['exec', '-i', CONTAINER, 'psql', '-U', 'pulsenet', '-qtAX', '-v', 'ON_ERROR_STOP=1'],
    { input: sql, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 },
  );
  if (result.status !== 0) throw new Error(result.stderr);
  return result.stdout;
}

const NOT_BLOCKED = `
  AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = $V AND b.blocked_id = p.author_id)
  AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = p.author_id AND b.blocked_id = $V)`;

/** The statements of FeedRepository, SearchRepository and others with fixed parameters. */
const FOLLOWING = `
WITH source AS (
  SELECT id FROM users WHERE id = $V
  UNION ALL
  SELECT u.id FROM follows f JOIN users u ON u.id = f.followee_id AND u.status = 'ACTIVE' WHERE f.follower_id = $V)
SELECT entry.cursor, entry.post_id, ru.username, rp.display_name,
  EXISTS (SELECT 1 FROM posts p JOIN users a ON a.id = p.author_id
          WHERE p.id = entry.post_id AND p.deleted_at IS NULL AND a.status = 'ACTIVE' ${NOT_BLOCKED}) AS visible
FROM (SELECT * FROM (
  SELECT e.* FROM source s CROSS JOIN LATERAL (
    SELECT id AS cursor, id AS post_id, NULL::bigint AS reposter FROM posts
    WHERE author_id = s.id AND parent_id IS NULL AND deleted_at IS NULL ORDER BY id DESC LIMIT 21) e
  UNION ALL
  SELECT e.* FROM source s CROSS JOIN LATERAL (
    SELECT id AS cursor, post_id, user_id AS reposter FROM reposts
    WHERE user_id = s.id ORDER BY id DESC LIMIT 21) e) merged ORDER BY cursor DESC LIMIT 21) entry
LEFT JOIN users ru ON ru.id = entry.reposter LEFT JOIN profiles rp ON rp.user_id = entry.reposter
ORDER BY entry.cursor DESC`;

const QUERIES = {
  'Following feed': FOLLOWING,
  'Latest feed': `SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
    WHERE p.parent_id IS NULL AND p.deleted_at IS NULL ${NOT_BLOCKED} ORDER BY p.id DESC LIMIT 21`,
  'Posts of one profile': `SELECT id FROM posts WHERE author_id = $V AND parent_id IS NULL AND deleted_at IS NULL
    ORDER BY id DESC LIMIT 21`,
  'Replies to a post': `SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
    WHERE p.parent_id = $P AND (p.deleted_at IS NULL OR p.reply_count > 0) ORDER BY p.id LIMIT 21`,
  'Full-text search': `SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
    WHERE p.search_vector @@ websearch_to_tsquery('simple', 'migration exciting') AND p.deleted_at IS NULL
    ORDER BY p.id DESC LIMIT 21`,
  'User search': `WITH hit AS (SELECT id FROM users WHERE username LIKE '%keller%'
    UNION SELECT user_id FROM profiles WHERE lower(display_name) LIKE '%keller%')
    SELECT u.id FROM hit JOIN users u ON u.id = hit.id JOIN profiles pr ON pr.user_id = u.id
    ORDER BY pr.follower_count DESC, u.id LIMIT 21`,
  'Posts with a hashtag': `SELECT ph.post_id FROM post_hashtags ph JOIN posts p ON p.id = ph.post_id AND p.deleted_at IS NULL
    WHERE ph.hashtag_id = (SELECT id FROM hashtags WHERE tag = 'java') ORDER BY ph.post_id DESC LIMIT 21`,
  Notifications: `SELECT id FROM notifications WHERE recipient_id = $V ORDER BY id DESC LIMIT 21`,
  'Unread count': `SELECT count(*) FROM notifications WHERE recipient_id = $V AND read_at IS NULL`,
  'Followers of a user': `SELECT f.id FROM follows f JOIN users u ON u.id = f.follower_id AND u.status = 'ACTIVE'
    WHERE f.followee_id = $V ORDER BY f.id DESC LIMIT 21`,
  'Bookmarks of a user': `SELECT id FROM bookmarks WHERE user_id = $V ORDER BY id DESC LIMIT 21`,
};

function measure(sql, prelude = '') {
  const explain = `EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) ${sql};`;
  const output = psql(
    `BEGIN; ${prelude} ${Array(RUNS).fill(`${explain} SELECT '=====';`).join('\n')} ROLLBACK;`,
  );
  const plans = output
    .split('=====')
    .slice(0, RUNS)
    .map((text) => JSON.parse(text)[0]);
  const kept = plans.slice(WARMUP_RUNS).sort((a, b) => a['Execution Time'] - b['Execution Time']);
  const median = kept[Math.floor(kept.length / 2)];
  const root = median.Plan;
  return {
    ms: median['Execution Time'],
    buffers: root['Shared Hit Blocks'] + root['Shared Read Blocks'],
    nodes: scans(root),
  };
}

/** Which tables and indexes the plan reads, e.g. "Seq Scan posts". */
function scans(node, found = new Set()) {
  if (/Scan/.test(node['Node Type']) && (node['Relation Name'] || node['Index Name'])) {
    found.add(`${node['Node Type']} ${node['Index Name'] ?? node['Relation Name']}`);
  }
  (node.Plans ?? []).forEach((child) => scans(child, found));
  return [...found];
}

const viewer = psql(
  `SELECT user_id FROM profiles WHERE following_count BETWEEN 38 AND 42 AND post_count >= 10 ORDER BY user_id LIMIT 1`,
).trim();
const parent = psql(`SELECT id FROM posts ORDER BY reply_count DESC, id LIMIT 1`).trim();
const bind = (sql) => sql.replaceAll('$V', viewer).replaceAll('$P', parent);

const indexes = psql(
  `SELECT string_agg(indexname, ', ') FROM pg_indexes WHERE schemaname = 'public' AND indexname IN (
     'ix_posts_author_timeline','ix_reposts_user_timeline','ix_posts_author_replies','ix_posts_latest','ix_posts_recent',
     'ix_posts_parent','ix_posts_root','ix_posts_quote','ix_post_hashtags_tag','ix_hashtags_prefix','ix_posts_search',
     'ix_users_username_trgm','ix_profiles_display_trgm','ix_follows_followee','ix_follows_follower','ix_bookmarks_user',
     'ix_notifications_recipient','ix_notifications_unread','ix_recent_searches_user')`,
).trim();
const dropIndexes = `DROP INDEX ${indexes};`;

const result = { measuredAt: new Date().toISOString(), runs: RUNS - WARMUP_RUNS, indexes: {}, pagination: [] };
result.dataset = JSON.parse(
  psql(`SELECT json_build_object('users', (SELECT count(*) FROM users), 'posts', (SELECT count(*) FROM posts),
    'follows', (SELECT count(*) FROM follows), 'notifications', (SELECT count(*) FROM notifications),
    'interactions', (SELECT count(*) FROM likes) + (SELECT count(*) FROM reposts) + (SELECT count(*) FROM bookmarks))`),
);

for (const [name, sql] of Object.entries(QUERIES)) {
  const without = measure(bind(sql), dropIndexes);
  const withIndexes = measure(bind(sql));
  result.indexes[name] = { without, with: withIndexes, factor: without.ms / withIndexes.ms };
  console.log(`${name}: ${without.ms.toFixed(2)} ms -> ${withIndexes.ms.toFixed(2)} ms`);
}

// The same page of the latest feed, once by OFFSET and once by cursor.
for (const depth of [0, 1_000, 10_000, 50_000]) {
  const where = 'parent_id IS NULL AND deleted_at IS NULL';
  const cursor = psql(`SELECT id FROM posts WHERE ${where} ORDER BY id DESC OFFSET ${depth} LIMIT 1`).trim();
  const offset = measure(`SELECT id, content FROM posts WHERE ${where} ORDER BY id DESC OFFSET ${depth} LIMIT 20`);
  const keyset = measure(`SELECT id, content FROM posts WHERE ${where} AND id <= ${cursor} ORDER BY id DESC LIMIT 20`);
  result.pagination.push({ depth, offset, keyset });
  console.log(`page after ${depth}: offset ${offset.ms.toFixed(2)} ms, cursor ${keyset.ms.toFixed(2)} ms`);
}

// The trending score in numeric (what EXTRACT returns) and in double precision.
const score = (cast) => `SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
  WHERE p.parent_id IS NULL AND p.deleted_at IS NULL AND p.created_at > now() - interval '7 days'
  ORDER BY (1 + p.like_count + 2 * (p.repost_count + p.quote_count) + 3 * p.reply_count)
    / power(greatest(extract(epoch FROM now() - p.created_at)${cast}, 0) / 3600 + 2, 1.5${cast}) DESC, p.id DESC LIMIT 200`;
result.trending = {
  candidates: Number(psql(`SELECT count(*) FROM posts WHERE parent_id IS NULL AND deleted_at IS NULL AND created_at > now() - interval '7 days'`)),
  numeric: measure(score('')).ms,
  doublePrecision: measure(score('::float8')).ms,
};
console.log(`trending score: numeric ${result.trending.numeric.toFixed(1)} ms, double ${result.trending.doublePrecision.toFixed(1)} ms`);

mkdirSync('benchmarks/results', { recursive: true });
writeFileSync('benchmarks/results/query-plans.json', JSON.stringify(result, null, 2));
