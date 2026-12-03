import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import { buildSample } from '../benchmark/gradle-cache-experiment-evidence.mjs';

const sha = 'a'.repeat(40);
const common = {
  GITHUB_REPOSITORY: 'YRootLab/OnMaru-backend', APPLICATION_SHA: sha, COHORT: 'cohort-1',
  RUN_ID: '10', RUN_ATTEMPT: '1', RUNNER_OS: 'Linux', JAVA_VERSION: '21', GRADLE_VERSION: '9.7.1',
};
const time = ['2026-12-03T00:00:00.000Z', '2026-12-03T00:01:00.000Z'];

test('seed evidence records the exact cache key and never counts as a measurement sample', () => {
  const evidence = buildSample({ ...common, PHASE: 'seed', ORDINAL: '0', CACHE_HIT: 'false', SEED_CACHE_KEY_CREATED: 'gradle-cache-cohort-1-seed-100' }, '> Task :modules:catalog:test', 0, ...time);
  assert.equal(evidence.status, 'success');
  assert.equal(evidence.experiment.seed_cache_key, 'gradle-cache-cohort-1-seed-100');
  assert.equal(evidence.validity.expected_cache_hit, false);
});

test('cold evidence rejects a Gradle test restored from build cache', () => {
  const evidence = buildSample({ ...common, PHASE: 'cold', ORDINAL: '1', CACHE_HIT: 'false' }, '> Task :modules:catalog:test FROM-CACHE', 0, ...time);
  assert.equal(evidence.status, 'invalid');
  assert.equal(evidence.validity.task_cache, false);
});

test('warm evidence requires exact restore success and a task output cache hit', () => {
  const valid = buildSample({ ...common, PHASE: 'warm', ORDINAL: '1', CACHE_HIT: 'true', SEED_CACHE_KEY: 'gradle-cache-cohort-1-seed-100' }, '> Task :modules:catalog:test FROM-CACHE', 0, ...time);
  assert.equal(valid.status, 'success');
  const miss = buildSample({ ...common, PHASE: 'warm', ORDINAL: '2', CACHE_HIT: 'false', SEED_CACHE_KEY: 'gradle-cache-cohort-1-seed-100' }, '> Task :modules:catalog:test', 0, ...time);
  assert.equal(miss.status, 'invalid');
});

test('dedicated workflow pins one leaf task and isolates cache only to manual experiment runs', async () => {
  const workflow = await readFile('.github/workflows/gradle-cache-experiment.yml', 'utf8');
  assert.match(workflow, /github\.ref == 'refs\/heads\/feature\/867-controlled-build-cache-cohort'/);
  assert.match(workflow, /:modules:catalog:test/);
  assert.match(workflow, /actions\/cache\/restore@v4/);
  assert.match(workflow, /inputs\.phase == 'warm'/);
  assert.match(workflow, /actions\/cache\/save@v4/);
  assert.match(workflow, /inputs\.phase == 'seed'/);
  assert.match(workflow, /cancel-in-progress: false/);
});
