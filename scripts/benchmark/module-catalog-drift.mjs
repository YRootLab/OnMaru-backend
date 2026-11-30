// Drift check between the affected-test module catalog and the Gradle build graph.
// Static approximation: settings include() paths plus project(":...") edges in build.gradle.kts.
// A mismatch means the planner could skip a dependent module (false negative), so it must fail.
import { readFile, readdir } from 'node:fs/promises';
import { join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const GRADLE_TEST = /:(adapters|modules|apps):([a-z0-9-]+):test\b/;
const PROJECT_DEP = /project\(":([^"]+)"\)/g;

export function gradleProjectFromTestCommand(command) {
  const match = GRADLE_TEST.exec(command ?? '');
  return match ? `${match[1]}:${match[2]}` : null;
}

export function gradleIncludes(settingsText) {
  return [...settingsText.matchAll(/include\("([^"]+)"\)/g)].map((match) => match[1]);
}

export function gradleProjectDependencies(buildText) {
  return [...buildText.matchAll(PROJECT_DEP)].map((match) => match[1].replace(/^:/, ''));
}

// Returns human-readable drift messages. Empty array means the catalog matches the build graph.
export function findCatalogDrift({ settingsText, buildFiles, catalog }) {
  const problems = [];
  const gradleModules = catalog.modules.filter((module) => module.kind === 'gradle');
  const idByProject = new Map();
  for (const module of gradleModules) {
    const project = gradleProjectFromTestCommand(module.test_command);
    if (!project) {
      problems.push(`${module.id}: test_command does not reference a Gradle :test task`);
      continue;
    }
    if (!idByProject.has(project)) idByProject.set(project, []);
    idByProject.get(project).push(module);
  }

  for (const project of gradleIncludes(settingsText)) {
    if (!idByProject.has(project)) problems.push(`${project}: Gradle project has no catalog entry`);
  }

  for (const [path, text] of Object.entries(buildFiles)) {
    const project = path.replace(/\/build\.gradle\.kts$/, '').replace(/\//g, ':');
    const entries = idByProject.get(project);
    if (!entries) continue;
    const expected = new Set(gradleProjectDependencies(text).flatMap((dependency) => (idByProject.get(dependency) ?? []).map((module) => module.id)));
    for (const entry of entries) {
      const declared = new Set(entry.depends_on ?? []);
      const missing = [...expected].filter((id) => !declared.has(id));
      const extra = [...declared].filter((id) => !expected.has(id));
      if (missing.length) problems.push(`${entry.id}: depends_on is missing ${missing.sort().join(', ')} (false negative risk)`);
      if (extra.length) problems.push(`${entry.id}: depends_on has ${extra.sort().join(', ')} not declared in the build`);
    }
  }
  return problems;
}

async function collectBuildFiles(root, dir = root, found = {}) {
  for (const entry of await readdir(dir, { withFileTypes: true })) {
    if (entry.name === 'node_modules' || entry.name === 'build' || entry.name.startsWith('.')) continue;
    const full = join(dir, entry.name);
    if (entry.isDirectory()) await collectBuildFiles(root, full, found);
    else if (entry.name === 'build.gradle.kts') found[relative(root, full)] = await readFile(full, 'utf8');
  }
  return found;
}

async function main() {
  const root = fileURLToPath(new URL('../../', import.meta.url));
  const catalog = JSON.parse(await readFile(join(root, '.github/benchmark-modules.yml'), 'utf8'));
  const settingsText = await readFile(join(root, 'settings.gradle.kts'), 'utf8');
  const buildFiles = await collectBuildFiles(root, join(root, 'adapters'));
  Object.assign(buildFiles, await collectBuildFiles(root, join(root, 'apps')), await collectBuildFiles(root, join(root, 'modules')));
  const problems = findCatalogDrift({ settingsText, buildFiles, catalog });
  if (problems.length) {
    console.error(`module catalog drift:\n- ${problems.join('\n- ')}`);
    process.exitCode = 1;
  } else {
    console.log('module catalog matches the Gradle build graph');
  }
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  await main();
}
