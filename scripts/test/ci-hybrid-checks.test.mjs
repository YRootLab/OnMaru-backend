import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import test from 'node:test';

import { selectCiChecks } from '../ci/select-ci-checks.mjs';

test('runs the runtime contract guard when only the canonical Journey OpenAPI changes', () => {
  assert.deepEqual(selectCiChecks(['docs/contracts/openapi/journey.openapi.yaml']), {
    hygiene: true,
    java: true,
    contract: true,
    ai: false,
  });
});

test('selects every check group for workflow and Gradle convention changes', () => {
  assert.deepEqual(selectCiChecks(['.github/workflows/ci.yml']), {
    hygiene: true,
    java: true,
    contract: true,
    ai: true,
  });
  assert.deepEqual(selectCiChecks(['build-logic/ci-performance.gradle.kts']), {
    hygiene: true,
    java: true,
    contract: true,
    ai: true,
  });
});

test('limits a focused AI change to its check group plus universal checks', () => {
  assert.deepEqual(selectCiChecks(['ai/src/onmaru_ai/main.py']), {
    hygiene: true,
    java: false,
    contract: true,
    ai: true,
  });
});

test('limits a focused backend change to its check group plus universal checks', () => {
  assert.deepEqual(selectCiChecks(['modules/catalog/src/main/java/CatalogService.java']), {
    hygiene: true,
    java: true,
    contract: true,
    ai: false,
  });
});

test('fails closed when a known module path is mixed with an unmapped runtime path', () => {
  assert.deepEqual(selectCiChecks([
    'modules/catalog/src/main/java/CatalogService.java',
    'workers/new-runtime/dispatch.py',
  ]), {
    hygiene: true,
    java: true,
    contract: true,
    ai: true,
  });
});

test('keeps documented root and documentation-only changes out of runtime test lanes', () => {
  assert.deepEqual(selectCiChecks(['README.md', 'docs/planning/ci-plan.md']), {
    hygiene: true,
    java: false,
    contract: true,
    ai: false,
  });
});

test('fails closed when a required check is skipped or fails', () => {
  const baseEnvironment = {
    HYGIENE_ENABLED: 'true',
    JAVA_ENABLED: 'false',
    CONTRACT_ENABLED: 'true',
    AI_ENABLED: 'false',
    HYGIENE_RESULT: 'success',
    JAVA_RESULT: 'skipped',
    CONTRACT_RESULT: 'success',
    AI_RESULT: 'skipped',
  };

  const success = spawnSync(process.execPath, ['scripts/ci/verify-required-checks.mjs'], {
    encoding: 'utf8',
    env: { ...process.env, ...baseEnvironment },
  });
  assert.equal(success.status, 0, success.stderr);

  const skippedEnabledCheck = spawnSync(process.execPath, ['scripts/ci/verify-required-checks.mjs'], {
    encoding: 'utf8',
    env: { ...process.env, ...baseEnvironment, JAVA_ENABLED: 'true' },
  });
  assert.notEqual(skippedEnabledCheck.status, 0);

  const failedUniversalCheck = spawnSync(process.execPath, ['scripts/ci/verify-required-checks.mjs'], {
    encoding: 'utf8',
    env: { ...process.env, ...baseEnvironment, CONTRACT_RESULT: 'failure' },
  });
  assert.notEqual(failedUniversalCheck.status, 0);
});

test('CI displays bilingual check names and preserves required check identity', async () => {
  const workflow = await readFile('.github/workflows/ci.yml', 'utf8');

  for (const job of ['plan', 'hygiene', 'java', 'contract', 'ai', 'verify']) {
    assert.match(workflow, new RegExp(`^  ${job}:$`, 'm'));
  }
  assert.match(workflow, /^  plan:\n    name: Change Analysis · 변경 파일별 검증 작업 선택$/m);
  assert.match(workflow, /^  hygiene:\n    name: Repository Checks · 저장소 규칙 검사$/m);
  assert.match(workflow, /^  java:\n    name: Backend Tests · 영향 모듈 테스트$/m);
  assert.match(workflow, /^  contract:\n    name: API & Data Contracts · API·데이터 계약 검증$/m);
  assert.match(workflow, /^  ai:\n    name: AI Quality Checks · AI 테스트 및 품질 평가$/m);
  assert.match(workflow, /^  verify:\n    # Keep the job's displayed\/check-run name as `verify`: branch protection and the baseline collector use it\.$/m);
  assert.doesNotMatch(workflow, /Affected Test Plan \(Shadow\)/);
  assert.match(workflow, /- name: Test Plan Compilation · 영향 테스트 계획 생성/);
  assert.match(workflow, /- name: Run selected Backend Tests · 선택된 백엔드 테스트 실행/);
  assert.match(workflow, /- name: Test Evidence · JUnit 실행 증거 생성/);
  assert.match(workflow, /- name: Required Verdict · 필수 검사 결과 판정/);
  assert.match(workflow, /^    needs: plan$/m);
  assert.match(workflow, /^    needs: \[plan, hygiene, java, contract, ai, database\]$/m);
  assert.match(workflow, /node scripts\/ci\/select-ci-checks\.mjs/);
  assert.match(workflow, /node scripts\/ci\/verify-required-checks\.mjs/);
  assert.match(workflow, /compile-affected-plan\.mjs/);
  assert.match(workflow, /-Ponmaru\.ci\.performance\.enabled=true/);
});

test('cold runs disable every dependency cache and isolate scratch directories', async () => {
  const workflow = await readFile('.github/workflows/ci.yml', 'utf8');
  const yaml = spawnSync('ruby', ['-ryaml', '-rjson', '-e',
    'puts JSON.generate(YAML.load(STDIN.read))'], {input: workflow, encoding: 'utf8'});
  assert.equal(yaml.status, 0, yaml.stderr);
  const { jobs } = JSON.parse(yaml.stdout);
  for (const job of ['java','database','ai','contract','hygiene']) {
    const steps = jobs[job].steps;
    const isolated = steps.findIndex(step => step.run === 'bash scripts/ci/cold-cache.sh');
    assert.ok(isolated >= 0);
    assert.equal(steps[isolated].if, "env.COLD_CI == 'true'");
    for (const [index, step] of steps.entries()) {
      const cache = step.with?.cache ?? step.with?.['enable-cache'];
      if (cache !== undefined || step.uses?.startsWith('actions/cache')) {
        assert.ok(index > isolated);
        assert.match(cache ?? step.if, /env\.COLD_CI != 'true'/);
      }
    }
  }
  assert.equal((workflow.match(/node scripts\/ci\/compile-affected-plan\.mjs/g) ?? []).length, 1);
  assert.match(workflow, /TEST_PLAN: .*needs\.plan\.outputs\.test_plan/);
});
