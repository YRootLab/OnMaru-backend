import { it } from 'node:test';
import assert from 'node:assert/strict';
import { validateVersions, validateChanges } from '../verify-migration-policy.mjs';
import { readdirSync } from 'node:fs';
import { directory } from '../verify-migration-policy.mjs';
it('validates all migration names and versions', () => validateVersions(readdirSync(directory)));
it('rejects duplicate numeric versions', () => assert.throws(() => validateVersions(['V074__a.sql','V074__b.sql']), /Duplicate/));
it('rejects malformed names', () => assert.throws(() => validateVersions(['V74__bad.sql']), /Invalid/));

it('rejects modification, deletion and rename of existing migrations', () => {
  for (const status of ['M', 'D', 'R100', 'T']) assert.throws(() => validateChanges(`${status}\tV001__baseline.sql`), /immutable/);
  assert.doesNotThrow(() => validateChanges('A\tV074__new.sql'));
});
