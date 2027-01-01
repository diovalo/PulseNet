// Runs the load tests against the isolated benchmark environment and stores the raw results.
//
//   node benchmarks/run.mjs            full matrix, about 35 minutes
//   node benchmarks/run.mjs --quick    one short repetition of everything, to check the setup
//
// 1. Cache comparison: five read scenarios with caching on and off, 25 virtual users.
//    The modes alternate in every round, so slow drifts affect both alike.
// 2. Scaling: the mixed workload (90 % reads) with 1 to 100 virtual users.
// 3. Writes: creating posts, and likes/follows, 25 virtual users. Last, because they add data.
import { execFileSync, spawnSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import os from 'node:os';

const quick = process.argv.includes('--quick');
const REPETITIONS = quick ? 1 : 3;
const DURATION = quick ? '5s' : '20s';
const WARMUP = '5s';
const JVM_WARMUP = quick ? '10s' : '40s';
const COMPOSE = (process.env.COMPOSE_FILE ?? 'compose.yaml,benchmarks/compose.bench.yaml')
  .split(',')
  .flatMap((file) => ['-f', file]);
const K6_IMAGE = 'grafana/k6:2.4.0';

const docker = (args, env = {}) =>
  execFileSync('docker', args, { encoding: 'utf8', env: { ...process.env, ...env }, maxBuffer: 1e8 });

function restart(cacheEnabled) {
  docker(['compose', ...COMPOSE, 'up', '-d', '--wait', '--wait-timeout', '600', 'backend'], {
    CACHE_ENABLED: String(cacheEnabled),
  });
  k6('mixed', 25, JVM_WARMUP); // The JIT compiler needs load before results become stable.
}

function k6(scenario, vus, duration = DURATION) {
  const args = ['run', '--rm', '--network', 'pulsenet-bench_default', '-v', `${process.cwd()}/benchmarks/k6:/k6:ro`];
  for (const [key, value] of Object.entries({ SCENARIO: scenario, VUS: vus, DURATION: duration, WARMUP })) {
    args.push('-e', `${key}=${value}`);
  }
  const result = spawnSync('docker', [...args, K6_IMAGE, 'run', '-q', '/k6/scenarios.js'], { encoding: 'utf8' });
  if (result.status !== 0) throw new Error(result.stderr);
  return JSON.parse(result.stdout);
}

async function metric(name, tags = {}) {
  const query = Object.entries(tags).map(([k, v]) => `tag=${k}:${v}`).join('&');
  // Without keep-alive: the runner blocks for a while and the server closes idle connections.
  const response = await fetch(`http://127.0.0.1:8091/actuator/metrics/${name}?${query}`, {
    headers: { Connection: 'close' },
  });
  if (!response.ok) return 0;
  return (await response.json()).measurements[0].value;
}

const cacheCounts = async () => ({
  hits: await metric('cache.gets', { result: 'hit' }),
  misses: await metric('cache.gets', { result: 'miss' }),
});

const psql = (sql) =>
  docker(['exec', 'pulsenet-bench-postgres-1', 'psql', '-U', 'pulsenet', '-qtAX', '-c', sql]).trim();

/** One run plus what happened inside the containers meanwhile. */
async function observe(scenario, vus) {
  const before = await cacheCounts();
  psql('SELECT pg_stat_statements_reset()');
  const sampling = sampleContainers();
  const run = k6(scenario, vus);
  const resources = sampling();
  const after = await cacheCounts();
  const hits = after.hits - before.hits;
  const lookups = hits + after.misses - before.misses;
  const [statements, databaseMs] = psql(
    `SELECT sum(calls), sum(total_exec_time) FROM pg_stat_statements WHERE query NOT LIKE '%pg_stat%'`,
  ).split('|').map(Number);
  return {
    ...run,
    cacheHitRatio: lookups > 0 ? hits / lookups : null,
    meanStatementMs: databaseMs / statements,
    statements,
    ...resources,
  };
}

/** `docker stats` in the background; the run itself blocks this process. */
function sampleContainers() {
  const name = `pulsenet-bench-stats-${process.pid}`;
  const script = `docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}' pulsenet-bench-backend-1 pulsenet-bench-postgres-1 pulsenet-bench-redis-1`;
  const file = `${os.tmpdir()}/${name}`;
  const shell = spawnSync('sh', ['-c', `(sleep 12; ${script} > ${file}) >/dev/null 2>&1 & echo $!`], { encoding: 'utf8' });
  if (shell.status !== 0) return () => ({}); // no POSIX shell (Windows): skip this extra
  return () => {
    const text = spawnSync('sh', ['-c', `sleep 1; cat ${file}; rm -f ${file}`], { encoding: 'utf8' }).stdout;
    const containers = {};
    for (const line of text.trim().split('\n').filter(Boolean)) {
      const [container, cpu, memory] = line.split(' ');
      containers[container.replace(/pulsenet-bench-|-1$/g, '')] = { cpuPercent: Number.parseFloat(cpu), memory };
    }
    return { containers };
  };
}

const output = {
  startedAt: new Date().toISOString(),
  environment: {
    cpu: os.cpus()[0].model.trim(),
    cores: os.cpus().length,
    memoryGiB: Math.round(os.totalmem() / 2 ** 30),
    system: `${os.type()} ${os.release()}`,
    docker: docker(['version', '--format', '{{.Server.Version}}']).trim(),
    note: 'Load generator, application, PostgreSQL and Redis share this machine.',
  },
  settings: { repetitions: REPETITIONS, duration: DURATION, warmup: WARMUP, jvmWarmup: JVM_WARMUP },
  runs: [],
};
const file = `benchmarks/results/load-test${quick ? '-quick' : ''}.json`;
mkdirSync('benchmarks/results', { recursive: true });

async function record(experiment, scenario, vus, repetition, extra = {}) {
  const run = await observe(scenario, vus);
  output.runs.push({ experiment, repetition, ...extra, ...run });
  writeFileSync(file, JSON.stringify(output, null, 2)); // Partial results survive an interruption.
  console.log(
    `${experiment} ${scenario} ${vus} VUs #${repetition} ${JSON.stringify(extra)}: ` +
      `${run.requestsPerSecond.toFixed(0)} req/s, p95 ${run.duration['p(95)'].toFixed(1)} ms, failed ${run.failed}`,
  );
}

restart(true);
output.dataset = JSON.parse(
  psql(`SELECT json_build_object('users', (SELECT count(*) FROM users), 'posts', (SELECT count(*) FROM posts),
    'interactions', (SELECT count(*) FROM likes) + (SELECT count(*) FROM reposts) + (SELECT count(*) FROM bookmarks),
    'follows', (SELECT count(*) FROM follows))`),
);
output.applicationVersion = await (await fetch('http://127.0.0.1:8091/actuator/info')).json();

for (let round = 1; round <= REPETITIONS; round++) {
  for (const cache of [false, true]) {
    restart(cache);
    for (const scenario of ['profile', 'post', 'trending', 'feed', 'search']) {
      await record('cache', scenario, 25, round, { cache });
    }
  }
}
for (let round = 1; round <= REPETITIONS; round++) {
  for (const vus of [1, 10, 25, 50, 100]) await record('scaling', 'mixed', vus, round);
}
for (let round = 1; round <= REPETITIONS; round++) {
  for (const scenario of ['create', 'interact']) await record('writes', scenario, 25, round);
}
output.finishedAt = new Date().toISOString();
writeFileSync(file, JSON.stringify(output, null, 2));
