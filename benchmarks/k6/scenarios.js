// One scenario per run: k6 run -e SCENARIO=feed -e VUS=25 -e DURATION=20s scenarios.js
// Closed model without think time: every virtual user sends its next request as soon as the
// previous one is answered. "VUs" are concurrent connections, not people.
import http from 'k6/http';
import { check } from 'k6';
import { Trend } from 'k6/metrics';

const BASE = `${__ENV.BASE_URL || 'http://backend:8080'}/api/v1`;
const SCENARIO = __ENV.SCENARIO || 'mixed';
const VUS = Number(__ENV.VUS || 10);
const WARMUP = __ENV.WARMUP || '5s';
const DURATION = __ENV.DURATION || '20s';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

export const options = {
  discardResponseBodies: false,
  setupTimeout: '120s',
  summaryTrendStats: ['avg', 'min', 'med', 'p(95)', 'p(99)', 'max'],
  scenarios: {
    // Same load, but tagged differently, so that it does not count.
    warmup: { executor: 'constant-vus', vus: VUS, duration: WARMUP, tags: { phase: 'warmup' } },
    measured: {
      executor: 'constant-vus',
      vus: VUS,
      startTime: WARMUP,
      duration: DURATION,
      gracefulStop: '5s',
      tags: { phase: 'measured' },
    },
  },
  // Thresholds that always pass; they make k6 report the measured phase separately.
  thresholds: {
    'http_req_duration{phase:measured}': ['max>=0'],
    'http_reqs{phase:measured}': ['count>=0'],
    'http_req_failed{phase:measured}': ['rate>=0'],
    'read_ms{phase:measured}': ['max>=0'],
    'write_ms{phase:measured}': ['max>=0'],
  },
};

const readTime = new Trend('read_ms', true);
const writeTime = new Trend('write_ms', true);

export function setup() {
  // Random starting points spread the sample over the whole history.
  const newest = http.get(`${BASE}/feed/latest?limit=1`).json('items.0.id');
  const cursors = Array.from({ length: 100 }, (_, i) => Math.floor((newest * (i + 1)) / 100));
  const posts = [];
  const users = new Map();
  http
    .batch(cursors.map((c) => ['GET', `${BASE}/feed/latest?limit=50&cursor=${c}`]))
    .forEach((page) =>
      page.json('items').forEach((post) => {
        posts.push(post.id);
        users.set(post.author.username, post.author.id);
      }),
    );
  const names = [...users.keys()];
  const logins = names.slice(0, 100).map((login) => [
    'POST',
    `${BASE}/auth/login`,
    JSON.stringify({ login, password: 'benchmark-only-1' }),
    { headers: JSON_HEADERS },
  ]);
  const tokens = http.batch(logins).map((r) => r.json('accessToken'));
  return { posts, names, ids: [...users.values()], tokens };
}

/** Popular items are read far more often than others: rank = n * u^3. */
const skewed = (list) => list[Math.floor(list.length * Math.pow(Math.random(), 3))];
const uniform = (list) => list[Math.floor(list.length * Math.random())];
const WORDS = ['index', 'coffee', 'train', 'migration', 'bread', 'bike', 'thesis', 'light'];
const PREFIXES = ['len', 'mar', 'keller', 'son', 'ann', 'rit', 'ber', 'nov'];

const signedIn = (data) => ({ Authorization: `Bearer ${data.tokens[__VU % data.tokens.length]}` });

function read(path, headers, name) {
  const response = http.get(BASE + path, { headers, tags: { name } });
  readTime.add(response.timings.duration);
  check(response, { 'status 200': (r) => r.status === 200 });
}

function write(method, path, body, headers, name) {
  const response = http.request(method, BASE + path, body && JSON.stringify(body), {
    headers: Object.assign({}, JSON_HEADERS, headers),
    tags: { name },
  });
  writeTime.add(response.timings.duration);
  check(response, { 'status 2xx': (r) => r.status >= 200 && r.status < 300 });
}

const actions = {
  profile: (d) => read(`/users/${skewed(d.names)}`, {}, 'profile'),
  post: (d) => read(`/posts/${skewed(d.posts)}`, {}, 'post'),
  feed: (d) => read('/feed/following?limit=20', signedIn(d), 'feed'),
  trending: () => read('/feed/trending?limit=20', {}, 'trending'),
  search: (d) =>
    Math.random() < 0.5
      ? read(`/search/posts?q=${uniform(WORDS)}`, {}, 'search posts')
      : read(`/search/users?q=${uniform(PREFIXES)}`, {}, 'search users'),
  create: (d) =>
    write('POST', '/posts', { content: `Load test ${__VU}-${__ITER} #benchmark` }, signedIn(d), 'create'),
  interact: (d) => {
    const on = Math.random() < 0.7 ? 'POST' : 'DELETE';
    if (Math.random() < 0.8) write(on, `/posts/${skewed(d.posts)}/likes`, null, signedIn(d), 'like');
    else write(on, `/users/${d.ids[100 + Math.floor(Math.random() * (d.ids.length - 100))]}/follow`, null, signedIn(d), 'follow');
  },
  /** 90 % reads, 10 % writes. */
  mixed: (d) => {
    const dice = Math.random();
    if (dice < 0.35) actions.feed(d);
    else if (dice < 0.55) actions.post(d);
    else if (dice < 0.7) actions.profile(d);
    else if (dice < 0.8) actions.trending(d);
    else if (dice < 0.9) actions.search(d);
    else if (dice < 0.98) actions.interact(d);
    else actions.create(d);
  },
};

export default function (data) {
  actions[SCENARIO](data);
}

export function handleSummary(data) {
  const pick = (name) => (data.metrics[`${name}{phase:measured}`] || { values: {} }).values;
  const seconds = Number.parseInt(DURATION, 10);
  const requests = pick('http_reqs').count || 0;
  return {
    stdout: JSON.stringify({
      scenario: SCENARIO,
      vus: VUS,
      seconds,
      requests,
      failed: Math.round((pick('http_req_failed').rate || 0) * requests),
      requestsPerSecond: requests / seconds,
      duration: pick('http_req_duration'),
      read: pick('read_ms'),
      write: pick('write_ms'),
    }),
  };
}
