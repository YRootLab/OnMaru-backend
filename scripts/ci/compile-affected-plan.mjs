import { readFile, writeFile } from 'node:fs/promises';

const ALWAYS_FULL = [
  '.github/', 'build-logic/', 'gradle/', 'scripts/ci/', 'scripts/test/',
  'docs/database/',
  'docs/contracts/openapi/journey.openapi.yaml',
  'settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', 'gradlew', 'gradlew.bat',
  'gradle/libs.versions.toml',
];
const ROOT_FILES = new Set(['README.md', 'AGENTS.md', 'CODEX.md', 'CLAUDE.md', 'GEMINI.md', 'CLINE.md', 'package.json']);
const KNOWN_NON_RUNTIME = ['docs/', '.github/ISSUE_TEMPLATE/', '.github/PULL_REQUEST_TEMPLATE/'];

function normalize(path) { return path.replace(/^\0/, '').replace(/\\/g, '/').trim(); }

export function compileAffectedPlan(changedFiles, catalog) {
  const files = [...new Set(changedFiles.map(normalize).filter(Boolean))];
  const modules = Array.isArray(catalog?.modules) ? catalog.modules : [];
  const reason = [];
  const full = (why) => ({ version: 1, mode: 'full-suite', reason: why, changed_files: files, selected_modules: modules.map((m) => m.id), gradle_tasks: [...new Set(modules.filter((m) => m.kind === 'gradle').map((m) => taskFrom(m.test_command)).filter(Boolean))], ai_tests: modules.some((m) => m.kind === 'pytest') });
  if (!files.length) return full('empty-change-set');
  if (modules.length === 0 || modules.some((m) => !m.id || !m.kind || !Array.isArray(m.paths) || !Array.isArray(m.depends_on) || !m.test_command)) return full('invalid-module-catalog');
  if (files.some((file) => file.startsWith('apps/spring-api/'))) return full('spring-api-change-requires-full-suite');
  if (files.some((file) => ALWAYS_FULL.some((prefix) => prefix.endsWith('/') ? file.startsWith(prefix) : file === prefix))) return full('shared-build-ci-or-schema-change');

  const directlyChanged = new Set();
  for (const file of files) {
    const matched = modules.filter((m) => m.paths.some((pattern) => pattern.endsWith('/**') ? file.startsWith(pattern.slice(0, -3)) : file === pattern));
    if (matched.length) for (const m of matched) directlyChanged.add(m.id);
    else if (KNOWN_NON_RUNTIME.some((prefix) => file.startsWith(prefix))) continue;
    else if (!KNOWN_NON_RUNTIME.some((prefix) => file.startsWith(prefix)) && !ROOT_FILES.has(file)) return full(`unmapped-path:${file}`);
  }
  if (!directlyChanged.size) {
    return { version: 1, mode: 'affected', reason: 'documentation-or-metadata-only', changed_files: files, selected_modules: [], gradle_tasks: [], ai_tests: false };
  }

  // Catalog edges are consumer -> dependencies, so walk reverse edges from changed modules.
  const affected = new Set(directlyChanged);
  let changed = true;
  while (changed) {
    changed = false;
    for (const module of modules) {
      if (!affected.has(module.id) && module.depends_on.some((dependency) => affected.has(dependency))) {
        affected.add(module.id);
        changed = true;
      }
    }
  }

  const directlyFullOnly = modules.filter((m) => m.tier === 'full-suite' && directlyChanged.has(m.id));
  if (directlyFullOnly.length) return full(`direct-full-suite-module:${directlyFullOnly.map((m) => m.id).join(',')}`);
  const selected = modules.filter((m) => affected.has(m.id) && m.tier !== 'full-suite');
  if (!selected.length) return full('zero-selection');
  reason.push(`direct:${[...directlyChanged].sort().join(',')}`);
  return {
    version: 1, mode: 'affected', reason: reason.join(';'), changed_files: files,
    selected_modules: selected.map((m) => m.id),
    gradle_tasks: [...new Set(selected.filter((m) => m.kind === 'gradle').map((m) => taskFrom(m.test_command)).filter(Boolean))],
    ai_tests: selected.some((m) => m.kind === 'pytest'),
  };
}

function taskFrom(command = '') {
  const matches = [...command.matchAll(/:([a-z0-9-]+):([a-z0-9-]+):test\b/g)];
  return matches.length === 1 ? `:${matches[0][1]}:${matches[0][2]}:test` : null;
}

function arg(args, key) { const i = args.indexOf(key); return i >= 0 ? args[i + 1] : undefined; }
const args = process.argv.slice(2);
if (process.argv[1]?.endsWith('compile-affected-plan.mjs')) {
  try {
    const filesPath = arg(args, '--changed-files');
    const catalogPath = arg(args, '--catalog');
    const outputPath = arg(args, '--output');
    if (!filesPath || !catalogPath || !outputPath) throw new Error('usage: --changed-files FILE --catalog FILE --output FILE');
    const [files, catalog] = await Promise.all([readFile(filesPath, 'utf8'), readFile(catalogPath, 'utf8')]);
    let plan;
    try {
      plan = compileAffectedPlan(files.split(/\r?\n/), JSON.parse(catalog));
    } catch (error) {
      const parsed = JSON.parse(catalog);
      plan = compileAffectedPlan([], parsed);
      plan.reason = `planner-error:${error.message}`;
    }
    await writeFile(outputPath, `${JSON.stringify(plan, null, 2)}\n`);
    process.stdout.write(`${plan.mode}: ${plan.reason}\n`);
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
