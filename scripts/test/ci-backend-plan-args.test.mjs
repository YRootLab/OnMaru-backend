import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { buildArgs } from '../ci/backend-plan-args.mjs';
import { compileAffectedPlan } from '../ci/compile-affected-plan.mjs';

const catalog = JSON.parse(readFileSync('.github/benchmark-modules.yml', 'utf8'));
const plan = (...files) => compileAffectedPlan(files, catalog);
const full = plan('apps/spring-api/build.gradle.kts');

test('full CI resolves bootJar first and keeps every selected test exactly once', () => {
  for (const n of ['1', '2']) {
    assert.deepEqual(buildArgs(full, n), [':apps:spring-api:bootJar', '-Ponmaru.ci.spring-forks=' + n, ...full.gradle_tasks]);
  }
  assert.throws(() => buildArgs(full, '3'));
  assert.throws(() => buildArgs({ ...full, gradle_tasks: [':modules:catalog:test'] }));
  assert.throws(() => buildArgs({ ...full, gradle_tasks: [] }));
});

test('metadata preserves reverse dependencies while unknown and shared paths retain full CI', () => {
  const path = 'modules/catalog/src/main/java/Catalog.java';
  const base = plan(path);
  for (const doc of ['handoff.md','improvements.md','project-roadmap.md','CHANGELOG.md']) {
    const mixed = plan(path, doc);
    assert.equal(mixed.mode, 'affected');
    assert.deepEqual(buildArgs(mixed), base.gradle_tasks);
    assert.deepEqual(mixed.selected_modules, base.selected_modules);
    for (const extra of ['new/script.sh','apps/spring-api/src/main/java/A.java','gradle.properties']) {
      assert.deepEqual(buildArgs(plan(path, doc, extra)), buildArgs(full));
    }
  }
});

test('workflow runs one Gradle invocation and leaves serial rollback available', () => {
  const workflow = readFileSync('.github/workflows/ci.yml', 'utf8');
  const step = workflow.split('- name: Run selected Backend Tests')[1].split('- name: Test Evidence')[0];
  assert.match(step, /node scripts\/ci\/backend-plan-args\.mjs/);
  assert.match(step, /vars\.CI_SPRING_FORKS/);
  assert.equal(step.match(/\.\/gradlew\b/g)?.length, 1);
  assert.throws(() => buildArgs({ ...full, gradle_tasks: [...full.gradle_tasks, '--exclude-task'] }));
});

test('parallel lanes preserve bootJar and module tests, refuse partial plans', () => {
  const workflow = readFileSync('.github/workflows/ci.yml', 'utf8');
  const lanes = JSON.parse(workflow.match(/lanes='(\["core".*?\])'/)[1]);
  assert.deepEqual(lanes, ['core','jdbc','schema']);
  const args = lanes.flatMap(lane => buildArgs(full, '2', lane));
  for (const task of [':apps:spring-api:bootJar', ...full.gradle_tasks]) {
    assert.equal(args.filter(a => a === task).length, task === ':apps:spring-api:test' ? lanes.length : 1);
  }
  assert.throws(() => buildArgs(full, '2', 'other'));
  assert.throws(() => buildArgs(plan('modules/catalog/src/main/java/C.java'), '2', 'jdbc'));
});
