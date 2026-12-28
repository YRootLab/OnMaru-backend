import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { compileAffectedPlan } from '../ci/compile-affected-plan.mjs';

const catalog = JSON.parse(await readFile('.github/benchmark-modules.yml', 'utf8'));

test('includes Spring runtime tests when only the canonical Journey OpenAPI changes', () => {
  const result = compileAffectedPlan(['docs/contracts/openapi/journey.openapi.yaml'], catalog);
  assert.ok(result.gradle_tasks.includes(':apps:spring-api:test'));
});

test('selects changed module and reverse dependency consumers', () => {
  const result = compileAffectedPlan(['modules/catalog/src/main/java/Catalog.java'], catalog);
  assert.equal(result.mode, 'affected');
  assert.ok(result.selected_modules.includes('catalog'));
  assert.ok(!result.selected_modules.some((id) => id.startsWith('spring-api-')));
  assert.ok(result.selected_modules.includes('persistence-jdbc'));
  assert.ok(result.selected_modules.includes('audio'));
});

test('fails closed when a known module change is mixed with an unmapped runtime path', () => {
  const result = compileAffectedPlan([
    'modules/catalog/src/main/java/Catalog.java',
    'workers/new-runtime/dispatch.py',
  ], catalog);
  assert.equal(result.mode, 'full-suite');
  assert.equal(result.reason, 'unmapped-path:workers/new-runtime/dispatch.py');
});

test('deleted and renamed paths retain their mapped module or full fallback', () => {
  const deletedKnownModule = compileAffectedPlan(['modules/catalog/src/main/java/Removed.java'], catalog);
  assert.equal(deletedKnownModule.mode, 'affected');
  assert.ok(deletedKnownModule.selected_modules.includes('catalog'));

  const renamedToUnknown = compileAffectedPlan(['workers/new-runtime/dispatch.py'], catalog);
  assert.equal(renamedToUnknown.mode, 'full-suite');
});

test('falls back to the full suite for shared workflow/build/schema and unmapped changes', () => {
  for (const file of ['.github/workflows/ci.yml', 'build-logic/src/main/kotlin/Rules.kt', 'docs/database/schema.md', 'unknown/runtime/file.bin', 'apps/spring-api/src/main/java/App.java']) {
    assert.equal(compileAffectedPlan([file], catalog).mode, 'full-suite', file);
  }
});

test('uses an empty execution plan for docs-only changes', () => {
  const result = compileAffectedPlan(['docs/guide.md'], catalog);
  assert.equal(result.mode, 'affected');
  assert.deepEqual(result.gradle_tasks, []);
  assert.equal(result.ai_tests, false);
});

test('falls back for an empty change set or invalid catalog', () => {
  assert.equal(compileAffectedPlan([], catalog).mode, 'full-suite');
  assert.equal(compileAffectedPlan(['modules/catalog/A.java'], { modules: [] }).mode, 'full-suite');
});
