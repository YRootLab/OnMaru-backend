"""Validate the proposed planner handshake and the unchanged MAP boundary."""
import json
from pathlib import Path

import yaml
from jsonschema import Draft202012Validator as Validator, FormatChecker
from openapi_spec_validator import validate

base = Path(__file__).resolve().parent
docs = base.parents[4]
draft = docs / "planning/map-collab/planner-draft"
merged = json.loads((base/"planner-room.openapi.json").read_text())
validate(merged)
ops = [op["operationId"] for group in merged["paths"].values() for op in group.values()]
assert len(ops) == len(set(ops)) == 41
for path, methods in yaml.safe_load((draft/"planner.openapi.yaml").read_text())["paths"].items():
    for method, op in methods.items():
        assert merged["paths"][path][method] == {**op, "tags": ["일정 v0.3"]}

def socket(path):
    schema = json.loads(path.read_text())
    Validator.check_schema(schema)
    return Validator(schema, format_checker=FormatChecker())

new = socket(base/"planner-room.ws.schema.json")
old = socket(docs/"contracts/schemas/map-collab-ws-message.schema.json")
examples = json.loads((draft/"examples.json").read_text())
for msg in examples["ws"] + [m for pair in examples["focus"] for m in pair.values()]:
    new.validate(msg)
    assert not old.is_valid(msg)
uid = "00000000-0000-4000-8000-000000000001"
room = dict(id=uid, status="ACTIVE", expiresAt=None)
welcome = dict(v=1, type="WELCOME", payload=dict(me=dict(memberId=uid, displayName="지민"),
               room=room, members=[], pins=[], lastSeq=0))
new.validate(welcome)
assert not old.is_valid(welcome)
room["expiresAt"] = "2026-12-26T01:00:00Z"
old.validate(welcome)
new.validate(welcome)
for schema in ("InviteWithToken", "InviteSummary"):
    assert merged["components"]["schemas"][schema]["properties"]["expiresAt"]["type"] == "string"
print("OK: 41 operations, v0.3 compatibility, WELCOME, invite expiry, WS and focus")

schemas = merged["components"]["schemas"]
assert schemas["PlaceInput"] == yaml.safe_load((draft/"planner.openapi.yaml").read_text())["components"]["schemas"]["PlaceInput"]
def validate_part(name, value):
    Validator({"components": merged["components"], "$ref": "#/components/schemas/"+name},
              format_checker=FormatChecker()).validate(value)

def reject(name, value):
    from jsonschema import ValidationError
    try:
        validate_part(name, value)
    except ValidationError:
        return
    raise AssertionError((name, value))

for kind, path in [('Local','kakao'), ('Catalog','catalog')]:
    op = merged["paths"][f"/planner/places/{path}/search"]["post"]
    for status, response in op["responses"].items():
        assert response["headers"]["Cache-Control"]["schema"]["const"] == "private, no-store"
        media = response["content"]["application/json"]
        for sample in media.get("examples", {"only":media}).values():
            validate_part(kind+"Page" if status=="200" else "SearchFailure", sample["value"] if "value" in sample else sample["example"])
    reject(kind+"Query", {"query":"  ", "page":1})
    reject(kind+"Query", {"query":"전주", "page":4})
    validate_part(kind+"Query", {"query":"전주", "page":1})
    result = op['responses']['200']['content']['application/json']
    result = (result['example'] if kind=='Local' else result['examples']['nearby']['value'])['items'][0]
    if kind=='Local':
        reject('PlaceInput',result)
        reject('LocalResult',dict(result,lat=35))
        reject('LocalResult',dict(result,placeUrl="https://place.map.kakao.com.example.org/1"))
        reject('LocalResult',dict(result,placeId="p-demo-01"))
    else:
        validate_part('PlaceInput',dict(placeId=result['placeId']))
reject('PlaceInput',dict(placeId='p-ext-abc'))
reject('PlaceInput',dict(candidateId='123'))
validate_part('PlaceInput',dict(custom=dict(name='점심 약속',kind='FOOD',point=None)))
print('OK: independent inputs, read-only Local, catalog and response boundaries')

coverage = merged["paths"]["/planner/places/coverage"]["get"]
validate_part("RegionCoverage", coverage["responses"]["200"]["content"]["application/json"]["example"])
op = merged["paths"]["/planner/places/catalog/search"]["post"]
samples = op["requestBody"]["content"]["application/json"]["examples"]
for sample in samples.values():
    validate_part("CatalogQuery", sample["value"])
near = samples["nearby"]["value"]["scope"]
area = samples["region"]["value"]["scope"]
for invalid in [dict(near, radiusM=0),dict(near, lat=91),dict(near, lng=181),
                dict(near,regionCode=area["regionCode"]), dict(area,lat=35),
                dict(area,regionCode=" "), {"type":"NEARBY"}]:
    reject("CatalogQuery", dict(scope=invalid,page=1))
reject("CatalogQuery", dict(page=1))
reject("CatalogQuery", dict(page=1,scope=area,category="MENU"))
reject("CatalogPage",dict(source="ONMARU",coverage="UNSUPPORTED",items=[result],hasMore=False))
print("OK: legacy keyword, region, radius, coverage, empty and unsupported")

# 지역 검색과 복귀 후 표시용 필드는 선택 사항이다. 쓰기 입력에는 외부 표시 값을 허용하지 않는다.
read = merged["paths"]["/trip-plans/{planId}"]["get"]["responses"]["200"]
stop = read["content"]["application/json"]["example"]["data"]["days"][0]["stops"][0]
validate_part("Stop", stop)
labels = dict(branchName=None, industryLabel="백반·한정식", districtName="완산구")
validate_part("Stop", dict(stop, address="전주시 완산구 어진길 119", **labels))
reject("Stop", dict(stop, address=42))
validate_part("CatalogResult", dict(result, **labels))
reject("PlaceInput", dict(placeId=result["placeId"], **labels))
html = (base / "swagger.html").read_text()
specs = json.loads(html.split('const specs=',1)[1].split(';const sel=document.querySelector',1)[0])
assert next(iter(specs.values())) == merged
print("OK: place labels, read-only boundaries, Swagger bundle")

# 문서에 실은 실제 저장 요청과 응답도 명세 변경 시 다시 검증한다.
import re
samples = re.findall(r'~~~json\n(.*?)\n~~~', (base/'api-and-data-contracts.md').read_text(), re.S)
command, reply = map(json.loads, samples[:2])
validate_part('Command',command)
validate_part('PreviewCommand',command)
validate_part('Receipt',reply['data'])
place = command['operations'][0]['place']
assert reply['data']['opId']==command['opId']
assert reply['data']['createdStops'][0]['clientId']==command['operations'][0]['clientId']
reject('PlaceInput',dict(place,catalogRevisionId='invalid'))
reject('PlaceInput',dict(place,provider='SEMAS'))
reject('CatalogResult',{k:v for k,v in dict(result,provider='SEMAS').items() if k!='catalogRevisionId'})
assert list(specs.values())[1]==yaml.safe_load((draft/'planner.openapi.yaml').read_text())
print('OK: national place revision, saved command and receipt')

assert schemas['Custom']==yaml.safe_load((draft/'planner.openapi.yaml').read_text())['components']['schemas']['Custom']
ddl=(draft/'model.sql').read_text().strip()
for path in [base/'api-and-data-contracts.md',base.parent/'prd.md']:
    assert ddl in path.read_text(),path
kinds=schemas['Custom']['properties']['kind']['enum']
assert "kind IN ("+",".join("'"+k+"'" for k in kinds)+")" in ddl
assert set(kinds)=={'HANOK','FOOD','CAFE','STAY','SIGHT','OTHER'}
for k in kinds:
    validate_part('PlaceInput',dict(custom=dict(name='내 장소',kind=k,point=None)))
reject('PlaceInput',dict(custom=dict(name='내 장소',kind='ALL',point=None)))
print('OK: Custom.kind, SQL, PRD and contract parity')

# REST 보정 이력과 WS 알림의 구조 및 순서 예시를 함께 검증한다.
changed = next(msg for msg in examples["ws"] if msg["type"] == "PLAN_CHANGED")
validate_part("Change", changed["payload"])
assert changed["payload"]["opId"] == examples["C1"]["response"]["data"]["opId"]
assert changed["payload"]["revision"] == examples["C1"]["response"]["data"]["planRevision"]
next_event = dict(changed["payload"], revision=43, opId="00000000-0000-4000-8000-000000000010")
new.validate(dict(changed, payload=next_event))
validate_part("ChangePage", dict(items=[changed["payload"], next_event], throughRevision=43, hasMore=False))
assert not new.is_valid(dict(changed, payload=dict(next_event, receipt={})))
print("OK: HTTP receipt, WS change, gap recovery and private receipt exclusion")
assert json.loads((base / "examples.json").read_text()) == examples
