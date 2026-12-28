// Node 22.20.0. 고정한 FE 소스의 요청 분기만 실행한다. 네트워크 연결은 없다.
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';

if (!process.argv[2]) throw new Error('infoMap.service.ts 파일 경로가 필요합니다.');
const source = readFileSync(process.argv[2], 'utf8');
assert.equal(createHash('sha256').update(source).digest('hex'),
  'd31e483f3664d2e7a2929c6f7e7bfaf6c4dc2178303c69ee454e42978c3942ad',
  'FE 50e7993의 infoMap.service.ts 원본으로 실행하세요.');

const code = stripTypeScriptTypes(source.split('\n').slice(2).join('\n'));
const mock = `
  const normalizeInfoCategory = value => value;
  export const calls = [];
  let mode;
  export function reset(next) { mode = next; calls.length = 0; }
  async function apiRequest(path, {params}) {
    calls.push(Number(params.zoomLevel));
    const [west, south, east, north] = params.bbox.split(',').map(Number);
    return {snapshotId: 'fixture', renderMode: mode, servedBbox: {west, south, east, north},
            items: [], totalCountInViewport: 0};
  }
`;
const service = await import('data:text/javascript;base64,' + Buffer.from(code + mock).toString('base64'));
for (const mode of ['PLACE', 'CLUSTER']) {
  for (const zoomLevel of [5, 6, 7]) {
    const preferPlaces = zoomLevel <= 6;
    service.reset(mode);
    await service.loadMapViewport({bbox: '127,35,128,36', category: 'HANOK', zoomLevel, preferPlaces});
    const expected = mode === 'CLUSTER' && preferPlaces ? 21 : 1;
    assert.deepEqual(service.calls, Array(expected).fill(preferPlaces ? 4 : zoomLevel));
    console.log(mode, 'level', zoomLevel, 'requested', service.calls[0], 'calls', service.calls.length);
  }
}
