import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const workflowPath = '.github/workflows/module-benchmark.yml';
const toolkitSha = 'a1f6fdcc9c2d5c4f7a44edf2f0b5162ea084b23a';

test('shadow benchmark caller uses the pinned read-only Toolkit contract', async () => {
  const workflow = await readFile(workflowPath, 'utf8');

  assert.match(workflow, /^name: Module Benchmark$/m);
  assert.match(workflow, /^on:\n  # Benchmarks are explicit experiments, separate from required CI\.[\s\S]*?  schedule:\n    - cron: '0 0 \* \* 1'\n  workflow_dispatch:/m);
  assert.doesNotMatch(workflow, /^  push:/m);
  assert.match(workflow, /^  workflow_dispatch:\n\npermissions:/m);
  assert.doesNotMatch(workflow, /^  pull_request:/m);
  assert.match(workflow, /^permissions:\n  contents: read$/m);
  assert.doesNotMatch(workflow, /secrets:\s*inherit|\b\w+: write\b|^\s*environment:/m);
  assert.match(workflow, new RegExp(`uses: YRootLab/OnMaru-backend-ci-toolkit/\\.github/workflows/module-benchmark\\.yml@${toolkitSha}`));
  assert.match(workflow, new RegExp(`^      toolkit_ref: ${toolkitSha}$`, 'm'));
  assert.match(workflow, /^      catalog_path: \.github\/benchmark-modules\.yml$/m);
  assert.match(workflow, /^      max_parallel: 4$/m);
  assert.match(workflow, /^      baseline_ref: develop$/m);
  assert.match(workflow, /^      comment_mode: none$/m);
  assert.match(workflow, /^      mode: develop$/m);
  assert.match(workflow, /^  summary:\n    needs: benchmark\n    if: always\(\)\n    runs-on: ubuntu-latest\n    permissions:\n      contents: read$/m);
  for (const output of ['result', 'comparison_id', 'manifest_uri', 'report_artifact', 'longest_module_duration_seconds', 'dag_critical_path_quality']) {
    assert.match(workflow, new RegExp(`needs\\.benchmark\\.outputs\\.${output}\\b`));
  }
  assert.doesNotMatch(workflow, /needs\.benchmark\.outputs\.critical_path_seconds/);
});
