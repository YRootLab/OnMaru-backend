import {it} from 'node:test';
import assert from 'node:assert/strict';
import {needsDatabaseGate} from '../ci/select-ci-checks.mjs';
it('routes migration and generated drift to the DB gate',()=>{
 for(const file of ['apps/spring-api/src/main/resources/db/migration/baseline/V075__test.sql','docs/database/generated/schema.md','scripts/database/render.py']) assert.equal(needsDatabaseGate([file]),true);
});
it('keeps prose-only changes out of the DB gate',()=> assert.equal(needsDatabaseGate(['docs/database/erd.md','README.md']),false));
it('falls back for empty selection and validates workflow changes',()=>{
 assert.equal(needsDatabaseGate([]),true);assert.equal(needsDatabaseGate(['.github/workflows/ci.yml']),true);
});

import {readFileSync} from 'node:fs';
it('requires database result and uses disposable generation with an upgrade failure probe',()=>{
 const workflow=readFileSync('.github/workflows/ci.yml','utf8');
 assert.match(workflow,/needs: \[plan, hygiene, java, contract, ai, database\]/);
 assert.match(workflow,/needs.database.result/);
 assert.match(workflow,/scripts\/ci\/database-docs-gate/);
 const generator=readFileSync('apps/spring-api/src/test/java/com/yrootlab/onmaru/testing/postgres/DatabaseDocumentationTests.java','utf8');
 assert.match(generator,/invalid::migrate/);
 assert.match(generator,/latest.validate\(\)/);
});
