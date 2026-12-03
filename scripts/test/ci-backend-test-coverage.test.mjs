import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));

test('full-suite plans compile every catalog Gradle test task', async () => {
  const catalog = JSON.parse(await readFile(join(root, '.github/benchmark-modules.yml'), 'utf8'));
  const workflow = await readFile(join(root, '.github/workflows/ci.yml'), 'utf8');
  const { compileAffectedPlan } = await import('../ci/compile-affected-plan.mjs');
  const plan = compileAffectedPlan(['.github/workflows/ci.yml'], catalog);
  const projects = catalog.modules.filter((item) => item.kind === 'gradle').map((module) => {
    const match = /:(adapters|modules|apps):([a-z0-9-]+):test\b/.exec(module.test_command ?? '');
    return match ? `:${match[1]}:${match[2]}:test` : null;
  }).filter(Boolean);
  assert.deepEqual(plan.gradle_tasks, [...new Set(projects)]);
  assert.match(workflow, /compile-affected-plan\.mjs/);
});
