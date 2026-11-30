// Builds a ci-performance-evidence/1.0 document from JUnit XML produced by Gradle.
// Only the `tests` layer is measured here. Every other layer is null (unavailable), never zero.
// Test suites whose Gradle `:test` task was FROM-CACHE or UP-TO-DATE are counted as verified_from_cache,
// not executed_now, and their recorded durations are excluded from this run's test time.
import { readFile, readdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const SHA = /^[0-9a-f]{40}$/;
const CACHED_OUTCOMES = new Set(['FROM-CACHE', 'UP-TO-DATE']);
const TASK_LINE = /> Task :((?:[a-z0-9-]+:)+)test(?:\s+(FROM-CACHE|UP-TO-DATE|NO-SOURCE|SKIPPED|FAILED))?\s*$/;

export async function findJUnitFiles(root) {
  const found = [];
  let entries;
  try {
    entries = await readdir(root, { withFileTypes: true });
  } catch {
    return found;
  }
  for (const entry of entries) {
    const full = join(root, entry.name);
    if (entry.isDirectory()) found.push(...await findJUnitFiles(full));
    else if (/^TEST-.*\.xml$/.test(entry.name)) found.push(full);
  }
  return found.sort();
}

// Gradle project key ("modules:catalog") for a result file under <module>/build/test-results.
export function projectOfResultFile(file) {
  const match = /(?:^|\/)(adapters|modules|apps)\/([a-z0-9-]+)\/build\/test-results\//.exec(file.replace(/\\/g, '/'));
  return match ? `${match[1]}:${match[2]}` : null;
}

// Map of Gradle project key -> outcome of its `:test` task, read from Gradle console output.
// A task without an outcome suffix was executed in this run.
export function parseTaskOutcomes(logText) {
  const outcomes = new Map();
  for (const line of logText.split(/\r?\n/)) {
    const match = TASK_LINE.exec(line);
    if (!match) continue;
    const project = match[1].replace(/:$/, '');
    outcomes.set(project, match[2] ?? 'EXECUTED');
  }
  return outcomes;
}

// Reads the root <testsuite> attributes of one Gradle JUnit XML file.
export function parseSuiteAttributes(xml) {
  const root = /<testsuite\b([^>]*)>/.exec(xml);
  if (!root) throw new Error('JUnit XML has no testsuite root');
  const attribute = (name) => {
    const match = new RegExp(`\\b${name}="([^"]*)"`).exec(root[1]);
    return match ? match[1] : null;
  };
  const count = (name) => {
    const value = attribute(name);
    const number = Number(value ?? 0);
    if (!Number.isInteger(number) || number < 0) throw new Error(`invalid ${name} in JUnit XML`);
    return number;
  };
  const seconds = Number(attribute('time') ?? 0);
  if (!Number.isFinite(seconds) || seconds < 0) throw new Error('invalid time in JUnit XML');
  return {
    tests: count('tests'),
    skipped: count('skipped'),
    failures: count('failures'),
    errors: count('errors'),
    seconds,
  };
}

export function summarizeSuites(suites) {
  return suites.reduce((total, suite) => ({
    tests: total.tests + suite.tests,
    skipped: total.skipped + suite.skipped,
    failures: total.failures + suite.failures,
    errors: total.errors + suite.errors,
    seconds: total.seconds + suite.seconds,
  }), { tests: 0, skipped: 0, failures: 0, errors: 0, seconds: 0 });
}

// summary: totals of all result suites. cached: totals of suites restored from cache (null when the
// Gradle console log was not provided, so execution counts are unknown rather than guessed).
export function buildEvidence({ summary, cached = null, source, toolchain, now = new Date(), producerVersion = '0.1.0' }) {
  if (!SHA.test(source.commitSha ?? '')) throw new Error('commitSha must be a 40-character lowercase SHA');
  // No JUnit files means nothing was measured: report null/unavailable, never a zero test count.
  const measured = summary !== null;
  const known = measured && cached !== null;
  const cachedRun = known ? cached.tests - cached.skipped : 0;
  const executed = known ? summary.tests - summary.skipped - cachedRun : null;
  const verified = known ? cachedRun : null;
  const executedSeconds = known ? summary.seconds - cached.seconds : summary?.seconds ?? 0;
  const quality = measured ? 'partial' : 'unavailable';
  return {
    schema: 'ci-performance-evidence/1.0',
    source: {
      repository: source.repository,
      commit_sha: source.commitSha,
      workflow: source.workflow,
      workflow_run_id: String(source.runId),
      run_attempt: Number(source.runAttempt),
    },
    producer: { name: 'onmaru-ci-performance-evidence', version: producerVersion },
    toolchain,
    clock: { utc_anchor: now.toISOString().replace(/\.\d{3}Z$/, 'Z'), uncertainty_ms: null },
    quality,
    timings_ms: {
      gradle_task: null,
      context_init: null,
      container_prepare: null,
      flyway: null,
      tests: measured ? Math.round(Math.max(0, executedSeconds) * 1000) : null,
    },
    test_universe: { digest: null, size: measured ? summary.tests : null },
    selected: { digest: null, count: measured ? summary.tests : null },
    execution: { executed_now: executed, verified_from_cache: verified },
    cache: {
      experiment_class: 'unknown',
      policy_digest: null,
      cacheIdentity: {
        layers: {
          dependency: { state: 'unknown' },
          build: { state: 'unknown' },
          configuration: { state: 'unknown' },
        },
        seedProvenance: { seeded: null, seed_input_digest: null },
      },
    },
  };
}

function options(args, name) {
  return args.flatMap((arg, index) => (arg === name ? [args[index + 1]] : []));
}

async function main() {
  const args = process.argv.slice(2);
  const resultsRoots = options(args, '--results-root');
  const [output] = options(args, '--output');
  const [gradleLog] = options(args, '--gradle-log');
  if (resultsRoots.length === 0 || !output) throw new Error('usage: ci-performance-evidence.mjs --results-root <dir> [--results-root <dir>...] [--gradle-log <file>] --output <file>');
  const files = (await Promise.all(resultsRoots.map(findJUnitFiles))).flat();
  const outcomes = gradleLog ? parseTaskOutcomes(await readFile(gradleLog, 'utf8')) : null;
  const all = [];
  const cached = [];
  for (const file of files) {
    const suite = parseSuiteAttributes(await readFile(file, 'utf8'));
    all.push(suite);
    const outcome = outcomes?.get(projectOfResultFile(file) ?? '');
    if (outcome && CACHED_OUTCOMES.has(outcome)) cached.push(suite);
  }
  const env = process.env;
  const evidence = buildEvidence({
    summary: files.length === 0 ? null : summarizeSuites(all),
    cached: outcomes && files.length > 0 ? summarizeSuites(cached) : null,
    source: {
      repository: env.GITHUB_REPOSITORY,
      commitSha: env.GITHUB_SHA,
      workflow: env.GITHUB_WORKFLOW ?? 'unknown',
      runId: env.GITHUB_RUN_ID ?? 'local',
      runAttempt: env.GITHUB_RUN_ATTEMPT ?? 1,
    },
    toolchain: {
      java: env.JAVA_VERSION ?? 'unknown',
      runner: env.RUNNER_OS ?? 'unknown',
    },
  });
  await writeFile(output, `${JSON.stringify(evidence, null, 2)}\n`);
  console.log(`ci-performance-evidence: ${files.length} JUnit files, ${evidence.test_universe.size} tests, from cache ${evidence.execution.verified_from_cache ?? 'unknown'}`);
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  await main();
}
