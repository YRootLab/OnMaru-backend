import { readFile, writeFile } from 'node:fs/promises';

const allChecks = Object.freeze({ hygiene: true, java: true, contract: true, ai: true });
const globalPrefixes = ['.github/', 'build-logic/', 'gradle/', 'scripts/benchmark/', 'scripts/ci/', 'scripts/test/'];
const globalFiles = new Set([
  'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'gradlew', 'gradlew.bat', 'scripts/verify-contracts',
]);
const safeRootFiles = new Set([
  'README.md', 'AGENTS.md', 'CODEX.md', 'CLAUDE.md', 'GEMINI.md', 'CLINE.md', 'CHANGELOG.md',
  'project-roadmap.md', 'handoff.md', 'improvements.md', 'package.json', 'package-lock.json',
]);

export function needsDatabaseGate(files) {
  return files.length === 0 || files.some(file =>
    file.startsWith('apps/spring-api/src/main/resources/db/migration/') ||
    file.startsWith('scripts/database/') || file.startsWith('gradle/') ||
    file.startsWith('build-logic/') || file.endsWith('.gradle.kts') || file === 'scripts/generate-database-docs' ||
    file === 'scripts/ci/database-docs-gate' || file === '.github/workflows/ci.yml' ||
    file === 'apps/spring-api/src/test/java/com/yrootlab/onmaru/testing/postgres/DatabaseDocumentationTests.java' ||
    file.startsWith('docs/database/generated/'));
}

export function selectCiChecks(changedFiles) {
  const files = [...new Set(changedFiles.map((file) => file.trim()).filter(Boolean))];
  if (files.length === 0 || files.some((file) => globalFiles.has(file) || globalPrefixes.some((prefix) => file.startsWith(prefix)))) {
    return { ...allChecks };
  }

  // A known module must not hide an unmapped path in the same change set.
  // Unrecognized root/top-level paths can affect build or runtime wiring, so fail closed.
  const unknown = files.some((file) =>
    !/^(apps|adapters|modules|ai|docs)\//.test(file) && !safeRootFiles.has(file));
  if (unknown) return { ...allChecks };

  return {
    hygiene: true,
    java: files.some((file) => /^(apps|adapters|modules)\//.test(file)
      || file === 'docs/contracts/openapi/journey.openapi.yaml'),
    contract: true,
    ai: files.some((file) => file.startsWith('ai/')),
  };
}

export function isKnownRootMetadata(file) {
  return safeRootFiles.has(file);
}

function option(args, name) {
  const index = args.indexOf(name);
  return index >= 0 ? args[index + 1] : undefined;
}

async function main() {
  const args = process.argv.slice(2);
  const changedFilesPath = option(args, '--changed-files');
  const githubOutputPath = option(args, '--github-output');
  if (!changedFilesPath) throw new Error('--changed-files is required');

  const checks = selectCiChecks((await readFile(changedFilesPath, 'utf8')).split(/\r?\n/));
  checks.database = needsDatabaseGate((await readFile(changedFilesPath, 'utf8')).split(/\r?\n/).filter(Boolean));
  const output = Object.entries(checks).map(([name, enabled]) => `${name}=${enabled}`).join('\n') + '\n';
  if (githubOutputPath) await writeFile(githubOutputPath, output, { flag: 'a' });
  else process.stdout.write(output);
}

if (import.meta.url === `file://${process.argv[1]}`) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
