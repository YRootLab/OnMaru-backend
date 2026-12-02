import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));

test('every Gradle test task in the module catalog runs in Backend Tests full verification', async () => {
  const catalog = JSON.parse(await readFile(join(root, '.github/benchmark-modules.yml'), 'utf8'));
  const workflow = await readFile(join(root, '.github/workflows/ci.yml'), 'utf8');
  const start = workflow.indexOf('\n  java:\n');
  const end = workflow.indexOf('\n  contract:\n', start);
  assert.ok(start >= 0 && end > start, 'java and contract job definitions must exist');
  const backendTestJob = workflow.slice(start, end);
  const projects = new Set();
  for (const module of catalog.modules.filter((item) => item.kind === 'gradle')) {
    const match = /:(adapters|modules|apps):([a-z0-9-]+):test\b/.exec(module.test_command ?? '');
    if (match) projects.add(`${match[1]}:${match[2]}`);
  }
  const missing = [...projects].filter((project) => !backendTestJob.includes(`:${project}:test`));
  assert.deepEqual(missing, [], 'these catalog test tasks are missing from Backend Tests full verification');
});
