import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

export function buildArgs({ mode, gradle_tasks: tasks }, forks = '2', lane = 'all') {
  if (!['full-suite', 'affected'].includes(mode) || !Array.isArray(tasks) || !tasks.length ||
      tasks.some(task => typeof task !== 'string' || !/^:(apps|modules|adapters):[a-z0-9-]+:test$/.test(task))) {
    throw new Error('Java CI requires a nonempty, valid Gradle test plan');
  }
  if (forks !== '1' && forks !== '2') throw new Error('Invalid Spring fork limit');
  const full = mode === 'full-suite';
  if (full && !tasks.includes(':apps:spring-api:test')) throw new Error('Missing Spring tests');
  if (lane !== 'all') {
    if (!full || !['core', 'web', 'jdbc', 'schema', 'upgrade'].includes(lane)) throw new Error('Invalid CI lane');
    return ['-Ponmaru.ci.lane=' + lane, '-Ponmaru.ci.spring-forks=' + forks,
      ...(lane === 'core' ? [':apps:spring-api:bootJar', ...tasks] : [':apps:spring-api:test'])];
  }
  // Preserve the compiler's exact test set. Resolve production dependencies before long tests.
  return [
    ...(full ? [':apps:spring-api:bootJar', '-Ponmaru.ci.spring-forks=' + forks] : []),
    ...tasks];
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const args = buildArgs(JSON.parse(readFileSync(process.argv[2], 'utf8')), process.env.CI_SPRING_FORKS, process.env.CI_LANE);
  console.log(args.join('\n'));
}
