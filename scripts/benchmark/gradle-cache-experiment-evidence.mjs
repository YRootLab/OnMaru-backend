import { appendFile, mkdir, readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

export function parseGradleTaskOutcomes(log) {
  const tasks = new Map();
  for (const line of String(log).split(/\r?\n/)) {
    const match = /^> Task (:[A-Za-z0-9_.:-]+)(?: (FROM-CACHE|UP-TO-DATE|NO-SOURCE|SKIPPED))?$/.exec(line.trim());
    if (match) tasks.set(match[1], match[2] || 'executed');
  }
  return [...tasks].map(([task, outcome]) => ({ task, outcome }));
}

export function buildSample(env, log, exitCode, startedAt, completedAt) {
  const taskOutcomes = parseGradleTaskOutcomes(log);
  const testTasks = taskOutcomes.filter(({ task }) => task.endsWith(':test'));
  const expectedCacheHit = env.PHASE === 'warm';
  const identityValid = /^[0-9a-f]{40}$/.test(env.APPLICATION_SHA || '') &&
    /^[a-zA-Z0-9._-]{1,64}$/.test(env.COHORT || '') &&
    ['seed', 'cold', 'warm'].includes(env.PHASE) && /^[0-3]$/.test(env.ORDINAL || '');
  const restoreValid = env.PHASE === 'warm' ? env.CACHE_HIT === 'true' : env.CACHE_HIT !== 'true';
  const workloadValid = testTasks.some(({ task }) => task === ':modules:catalog:test');
  const taskCacheValid = env.PHASE === 'seed' || env.PHASE === 'cold'
    ? testTasks.every(({ outcome }) => outcome !== 'FROM-CACHE')
    : testTasks.some(({ outcome }) => outcome === 'FROM-CACHE');
  const status = identityValid && restoreValid && workloadValid && taskCacheValid && Number(exitCode) === 0 ? 'success' : 'invalid';
  return {
    schema: 'gradle-cache-experiment-evidence/1.0',
    status,
    repository: env.GITHUB_REPOSITORY || 'unknown',
    source: { commit_sha: env.APPLICATION_SHA || 'unknown', workflow_run_id: env.RUN_ID || 'unknown', run_attempt: Number(env.RUN_ATTEMPT || 0) },
    experiment: {
      cohort: env.COHORT || 'unknown', phase: env.PHASE || 'unknown', ordinal: Number(env.ORDINAL),
      seed_cache_key: env.PHASE === 'seed' ? env.SEED_CACHE_KEY_CREATED : env.SEED_CACHE_KEY || null,
      cache_restore_hit: env.CACHE_HIT === 'true',
    },
    environment: { runner_os: env.RUNNER_OS || 'unknown', java_version: env.JAVA_VERSION || 'unknown', gradle_version: env.GRADLE_VERSION || 'unknown' },
    workload: { task: ':modules:catalog:test', task_outcomes: testTasks },
    gradle_exit_code: Number(exitCode),
    duration_seconds: Math.max(0, (Date.parse(completedAt) - Date.parse(startedAt)) / 1000),
    validity: { identity: identityValid, expected_cache_hit: expectedCacheHit, restore: restoreValid, workload: workloadValid, task_cache: taskCacheValid },
  };
}

async function main() {
  const env = process.env;
  const temp = env.RUNNER_TEMP;
  const logPath = join(temp, 'gradle.log');
  const exitPath = join(temp, 'gradle-exit-code');
  const startPath = join(temp, 'gradle-started-at');
  const completedPath = join(temp, 'gradle-completed-at');
  let log = '';
  let exitCode = 1;
  try { log = await readFile(logPath, 'utf8'); } catch { /* preserve unavailable evidence as invalid */ }
  try { exitCode = Number((await readFile(exitPath, 'utf8')).trim()); } catch { /* keep failure default */ }
  const startedAt = await readFile(startPath, 'utf8').then(value => value.trim()).catch(() => new Date().toISOString());
  const completedAt = await readFile(completedPath, 'utf8').then(value => value.trim()).catch(() => new Date().toISOString());
  const sample = buildSample(env, log, exitCode, startedAt, completedAt);
  const output = join(temp, 'gradle-cache-experiment.json');
  await mkdir(temp, { recursive: true });
  await writeFile(output, `${JSON.stringify(sample, null, 2)}\n`);
  if (env.GITHUB_STEP_SUMMARY) await writeFile(env.GITHUB_STEP_SUMMARY, `## Gradle Build Cache sample\n\n- status: \`${sample.status}\`\n- phase: \`${sample.experiment.phase}\`\n- duration: ${sample.duration_seconds.toFixed(1)} s\n- cache restore hit: \`${sample.experiment.cache_restore_hit}\`\n- catalog test task: \`${sample.workload.task_outcomes.map(x => x.outcome).join(', ') || 'unavailable'}\`\n`, { flag: 'a' });
  if (sample.status !== 'success') process.exitCode = 1;
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) await main();
