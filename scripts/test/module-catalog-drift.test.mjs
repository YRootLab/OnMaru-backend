import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, readdir } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { findCatalogDrift, gradleProjectDependencies } from '../benchmark/module-catalog-drift.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));

async function realBuildFiles() {
  const found = {};
  for (const top of ['adapters', 'apps', 'modules']) {
    for (const dir of await readdir(join(root, top), { withFileTypes: true })) {
      if (!dir.isDirectory()) continue;
      const path = `${top}/${dir.name}/build.gradle.kts`;
      try { found[path] = await readFile(join(root, path), 'utf8'); } catch { /* module without build file */ }
    }
  }
  return found;
}

const entry = (id, project, depends_on = []) => ({ id, kind: 'gradle', paths: [], depends_on, test_command: `./gradlew :${project}:test --no-daemon` });

test('the committed module catalog matches the Gradle project graph', async () => {
  const catalog = JSON.parse(await readFile(join(root, '.github/benchmark-modules.yml'), 'utf8'));
  const problems = findCatalogDrift({
    settingsText: await readFile(join(root, 'settings.gradle.kts'), 'utf8'),
    buildFiles: await realBuildFiles(),
    catalog,
  });
  assert.deepEqual(problems, []);
});

test('reports a dependency the catalog omits as a false-negative risk', () => {
  const problems = findCatalogDrift({
    settingsText: 'include("modules:catalog")\ninclude("adapters:persistence-jdbc")\n',
    buildFiles: {
      'modules/catalog/build.gradle.kts': '',
      'adapters/persistence-jdbc/build.gradle.kts': 'implementation(project(":modules:catalog"))\n',
    },
    catalog: { modules: [
      entry('catalog', 'modules:catalog'),
      entry('persistence-jdbc', 'adapters:persistence-jdbc', []),
    ] },
  });
  assert.equal(problems.length, 1);
  assert.match(problems[0], /persistence-jdbc: depends_on is missing catalog/);
});

test('reports Gradle projects that have no catalog entry', () => {
  const problems = findCatalogDrift({
    settingsText: 'include("modules:stamp")\n',
    buildFiles: {},
    catalog: { modules: [] },
  });
  assert.deepEqual(problems, ['modules:stamp: Gradle project has no catalog entry']);
});

test('extracts project dependencies from build scripts', () => {
  assert.deepEqual(
    gradleProjectDependencies('implementation(project(":modules:journey"))\napi(project(":modules:catalog"))'),
    ['modules:journey', 'modules:catalog'],
  );
});
