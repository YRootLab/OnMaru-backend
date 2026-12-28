import { execFileSync } from 'node:child_process';
import { readdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

export const directory = 'apps/spring-api/src/main/resources/db/migration/baseline';
export function validateVersions(files) {
  const seen = new Set();
  for (const file of files.filter(name => name.endsWith('.sql'))) {
    const match = /^V(\d{3,})__[a-z0-9_]+\.sql$/.exec(file);
    if (!match) throw new Error(`Invalid migration name: ${file}`);
    const version = Number(match[1]);
    if (seen.has(version)) throw new Error(`Duplicate migration version: ${version}`);
    seen.add(version);
  }
}
export function validateChanges(changed) {
  for (const line of changed.trim().split("\n").filter(Boolean)) {
    const [status, path] = line.split("\t");
    if (status !== "A") throw new Error(`Existing migration is immutable: ${path} (${status})`);
  }
}
export function verify(base) {
  validateVersions(readdirSync(directory));
  const changed = execFileSync('git', ['diff', '--name-status', '--no-renames', base, '--', directory], {encoding:'utf8'});
  validateChanges(changed);
}
if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  verify(process.argv[2] || 'origin/develop');
  console.log('Validated migration names, unique versions and immutability');
}
