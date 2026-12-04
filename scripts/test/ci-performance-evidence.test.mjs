import test from 'node:test';
import assert from 'node:assert/strict';
import { buildEvidence, parseSuiteAttributes, summarizeSuites } from '../benchmark/ci-performance-evidence.mjs';

const sha = 'a'.repeat(40);
const source = { repository: 'YRootLab/OnMaru-backend', commitSha: sha, workflow: 'CI', runId: 1, runAttempt: 1 };
const toolchain = { java: '21', runner: 'Linux' };

test('parses the root testsuite attributes of a Gradle JUnit XML file', () => {
  const xml = '<?xml version="1.0"?>\n<testsuite name="X" tests="5" skipped="1" failures="0" errors="0" time="2.5" timestamp="t">\n<testcase name="a" time="0.1"/>\n</testsuite>';
  assert.deepEqual(parseSuiteAttributes(xml), { tests: 5, skipped: 1, failures: 0, errors: 0, seconds: 2.5 });
});

test('rejects XML without a testsuite root or with invalid counts', () => {
  assert.throws(() => parseSuiteAttributes('<root/>'), /no testsuite root/);
  assert.throws(() => parseSuiteAttributes('<testsuite tests="-1" time="0"/>'), /invalid tests/);
});

test('builds a schema-shaped partial document that measures only the tests layer', () => {
  const summary = summarizeSuites([
    { tests: 3, skipped: 1, failures: 0, errors: 0, seconds: 1.5 },
    { tests: 2, skipped: 0, failures: 0, errors: 0, seconds: 0.5 },
  ]);
  const evidence = buildEvidence({ summary, source, toolchain, now: new Date('2026-11-26T00:00:00.123Z') });

  assert.equal(evidence.schema, 'ci-performance-evidence/1.0');
  assert.equal(evidence.quality, 'partial');
  assert.equal(evidence.timings_ms.tests, 2000);
  assert.equal(evidence.timings_ms.gradle_task, null, 'unmeasured layers must be null, not zero');
  assert.equal(evidence.test_universe.size, 5);
  assert.deepEqual(evidence.execution, { executed_now: 4, verified_from_cache: 0 });
  assert.equal(evidence.clock.utc_anchor, '2026-11-26T00:00:00Z');
  assert.equal(evidence.clock.uncertainty_ms, null);
  assert.deepEqual(evidence.cache.cacheIdentity.layers.build, { state: 'unknown' });
});

test('reports unavailable instead of a zero count when no result files exist', () => {
  const evidence = buildEvidence({ summary: null, source, toolchain });
  assert.equal(evidence.quality, 'unavailable');
  assert.equal(evidence.test_universe.size, null);
  assert.equal(evidence.selected.count, null);
  assert.equal(evidence.execution.executed_now, null);
  assert.equal(evidence.timings_ms.tests, null);
});

test('rejects a commit SHA that is not a 40-character lowercase hex string', () => {
  assert.throws(() => buildEvidence({ summary: null, source: { ...source, commitSha: 'HEAD' }, toolchain }), /commitSha/);
});
