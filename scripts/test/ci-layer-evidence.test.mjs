import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, mkdir, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { collectLayerEvidence } from '../benchmark/ci-layer-evidence.mjs';
import { selectCiChecks } from '../ci/select-ci-checks.mjs';

test('layer evidence aggregates available lifecycle events and keeps missing layers unavailable', async () => {
  const root = await mkdtemp(join(tmpdir(), 'onmaru-layer-evidence-'));
  try {
    await mkdir(join(root, 'apps', 'spring-api', 'build', 'ci-performance'), { recursive: true });
    await writeFile(join(root, 'gradle.json'), JSON.stringify({
      schema: 'onmaru-ci-layer-events/1.0',
      tasks: [{ task: ':apps:spring-api:test', outcome: 'EXECUTED', duration_ms: 250 }],
    }));
    await writeFile(join(root, 'apps', 'spring-api', 'build', 'ci-performance', 'layer-events-4.json'), JSON.stringify({
      schema: 'onmaru-ci-layer-events/1.0',
      events: [
        { layer: 'spring_context', category: 'test_context', duration_ms: 70, outcome: 'success' },
        { layer: 'testcontainers', category: 'postgres', duration_ms: 90, outcome: 'success' },
        { layer: 'flyway', category: 'template_migration', duration_ms: 30, outcome: 'success' },
      ],
    }));
    await writeFile(join(root, 'apps', 'spring-api', 'build', 'TEST-sample.xml'),
      '<testsuite tests="3" skipped="1" failures="0" errors="0" time="0.125"></testsuite>');
    const evidence = await collectLayerEvidence({
      roots: [join(root, 'apps')], gradlePath: join(root, 'gradle.json'),
      source: { repository: 'YRootLab/OnMaru-backend', commitSha: 'a'.repeat(40), runId: '123', runAttempt: 1 },
    });
    assert.equal(evidence.layers.gradle.duration_ms, 250);
    assert.equal(evidence.layers.junit.test_count, 3);
    assert.equal(evidence.layers.spring_context.duration_ms, 70);
    assert.equal(evidence.layers.testcontainers.duration_ms, 90);
    assert.equal(evidence.layers.flyway.duration_ms, 30);
  } finally {
    await rm(root, { recursive: true, force: true });
  }
});

test('unmeasured layers remain unavailable instead of zero', async () => {
  const root = await mkdtemp(join(tmpdir(), 'onmaru-layer-empty-'));
  try {
    const evidence = await collectLayerEvidence({
      roots: [root], gradlePath: join(root, 'missing.json'), source: {},
    });
    for (const layer of Object.values(evidence.layers)) {
      assert.equal(layer.status, 'unavailable');
      assert.equal(layer.duration_ms, null);
    }
  } finally {
    await rm(root, { recursive: true, force: true });
  }
});

test('benchmark evidence changes select the full CI matrix', () => {
  assert.deepEqual(selectCiChecks(['scripts/benchmark/ci-layer-evidence.mjs']), {
    hygiene: true, java: true, contract: true, ai: true,
  });
});
