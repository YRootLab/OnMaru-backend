// Aggregates lifecycle measurements without turning unavailable layers into zeroes.
import { readFile, readdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

async function filesUnder(root, predicate) {
  const found = [];
  let entries;
  try { entries = await readdir(root, { withFileTypes: true }); } catch { return found; }
  for (const entry of entries) {
    const path = join(root, entry.name);
    if (entry.isDirectory()) found.push(...await filesUnder(path, predicate));
    else if (predicate(entry.name)) found.push(path);
  }
  return found.sort();
}

function emptyLayer() {
  return { status: 'unavailable', event_count: null, duration_ms: null, outcomes: {} };
}

function summarize(events) {
  if (events.length === 0) return emptyLayer();
  const outcomes = {};
  for (const event of events) outcomes[event.outcome] = (outcomes[event.outcome] ?? 0) + 1;
  return {
    status: 'measured',
    event_count: events.length,
    duration_ms: events.reduce((sum, event) => sum + event.duration_ms, 0),
    outcomes,
  };
}

export async function collectLayerEvidence({ roots, gradlePath, source, now = new Date() }) {
  const gradle = await readFile(gradlePath, 'utf8').then((text) => JSON.parse(text)).catch(() => null);
  const eventFiles = (await Promise.all(roots.map((root) => filesUnder(root, (name) => /^layer-events-\d+\.json$/.test(name))))).flat();
  const events = [];
  for (const path of eventFiles) {
    try {
      const document = JSON.parse(await readFile(path, 'utf8'));
      if (document.schema === 'onmaru-ci-layer-events/1.0' && Array.isArray(document.events)) events.push(...document.events);
    } catch { /* Malformed optional evidence is counted as unavailable for that file. */ }
  }

  const junitFiles = (await Promise.all(roots.map((root) => filesUnder(root, (name) => /^TEST-.*\.xml$/.test(name))))).flat();
  const junit = [];
  for (const path of junitFiles) {
    try {
      const xml = await readFile(path, 'utf8');
      const root = /<testsuite\b([^>]*)>/.exec(xml);
      if (!root) continue;
      const attr = (name) => new RegExp(`\\b${name}="([^\"]*)"`).exec(root[1])?.[1];
      const tests = Number(attr('tests') ?? 0);
      const skipped = Number(attr('skipped') ?? 0);
      const seconds = Number(attr('time') ?? 0);
      if (![tests, skipped, seconds].every(Number.isFinite) || tests < 0 || skipped < 0 || seconds < 0) continue;
      junit.push({ tests, skipped, duration_ms: Math.round(seconds * 1000) });
    } catch { /* A bad optional XML file does not erase other suite evidence. */ }
  }

  const gradleTasks = gradle?.schema === 'onmaru-ci-layer-events/1.0' && Array.isArray(gradle.tasks)
    ? gradle.tasks : [];
  const layerEvents = (layer) => events.filter((event) => event.layer === layer);
  return {
    schema: 'onmaru-ci-layer-evidence/1.0',
    source: { repository: source.repository ?? null, commit_sha: source.commitSha ?? null,
      workflow_run_id: source.runId ?? null, run_attempt: Number(source.runAttempt ?? 1) },
    collected_at: now.toISOString(),
    timing_note: 'Task and lifecycle durations can overlap; their sum is not a critical-path estimate.',
    layers: {
      gradle: gradleTasks.length === 0 ? emptyLayer() : {
        status: 'measured', event_count: gradleTasks.length,
        duration_ms: gradleTasks.reduce((sum, task) => sum + task.duration_ms, 0),
        outcomes: gradleTasks.reduce((counts, task) => { counts[task.outcome] = (counts[task.outcome] ?? 0) + 1; return counts; }, {}),
        tasks: gradleTasks,
      },
      junit: junit.length === 0 ? emptyLayer() : {
        status: 'measured', event_count: junit.length,
        test_count: junit.reduce((sum, suite) => sum + suite.tests, 0),
        skipped_count: junit.reduce((sum, suite) => sum + suite.skipped, 0),
        duration_ms: junit.reduce((sum, suite) => sum + suite.duration_ms, 0), outcomes: {},
      },
      spring_context: summarize(layerEvents('spring_context')),
      testcontainers: summarize(layerEvents('testcontainers')),
      flyway: summarize(layerEvents('flyway')),
    },
  };
}

async function main() {
  const args = process.argv.slice(2);
  const output = args[args.indexOf('--output') + 1];
  if (!output) throw new Error('usage: ci-layer-evidence.mjs --output <path>');
  const evidence = await collectLayerEvidence({
    roots: ['adapters', 'apps', 'modules'],
    gradlePath: 'build/ci-performance/gradle-task-events.json',
    source: { repository: process.env.GITHUB_REPOSITORY, commitSha: process.env.GITHUB_SHA,
      runId: process.env.GITHUB_RUN_ID, runAttempt: process.env.GITHUB_RUN_ATTEMPT },
  });
  await writeFile(output, `${JSON.stringify(evidence, null, 2)}\n`);
  console.log(`CI layer evidence: ${Object.entries(evidence.layers).map(([name, layer]) => `${name}=${layer.status}`).join(', ')}`);
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) await main();
