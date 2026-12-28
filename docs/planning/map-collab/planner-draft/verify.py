"""플래너 초안과 FE 시나리오를 함께 검사한다. 서버나 DB는 호출하지 않는다."""
import json
from copy import deepcopy
from pathlib import Path
from uuid import UUID

import yaml
from jsonschema import Draft202012Validator as Validator, FormatChecker
from openapi_spec_validator import validate

root = Path(__file__).parent
api = yaml.safe_load((root / "planner.openapi.yaml").read_text())
ws = json.loads((root / "planner.ws.schema.json").read_text())
examples = json.loads((root / "examples.json").read_text())
validate(api)
Validator.check_schema(ws)
socket = Validator(ws, format_checker=FormatChecker())
operations = {op["operationId"]: op for methods in api["paths"].values() for op in methods.values()}


def check(schema, data):
    contract = {"components": api["components"], **schema}
    Validator(contract, format_checker=FormatChecker()).validate(data)


count = 0
for operation in operations.values():
    for section in [operation.get("requestBody", {}), *operation["responses"].values()]:
        media = section.get("content", {}).get("application/json", {})
        if "example" in media:
            check(media["schema"], media["example"])
            count += 1

for msg in examples["ws"]:
    socket.validate(msg)
ready = deepcopy(examples["ws"][0])
assert ready["payload"]["planId"] and ready["payload"]["expiresAt"] is None
ready["payload"]["expiresAt"] = "2026-12-26T01:00:00Z"
assert not socket.is_valid(ready)
ready["payload"].update(planId=None, revision=0)
socket.validate(ready)

for pair in examples["focus"]:
    for msg in pair.values():
        socket.validate(msg)
    assert pair["send"]["payload"]["focus"] == pair["receive"]["payload"]["focus"]
    spoof = deepcopy(pair["send"])
    spoof["payload"]["memberId"] = pair["receive"]["payload"]["memberId"]
    assert not socket.is_valid(spoof)
bad = deepcopy(examples["focus"][2]["send"])
bad["payload"]["focus"]["stopId"] = None
assert not socket.is_valid(bad)

for pair in examples["focus"]:
    refresh = deepcopy(pair["send"])
    refresh["payload"]["refresh"] = True
    assert socket.is_valid(refresh) == (refresh["payload"]["focus"]["surface"] != "CLEAR")

# 여행 기간을 겹치지 않는 60일로 교체하면 제거 60일과 생성 60일이 함께 바뀐다.
change = deepcopy(examples["ws"][1])
change["payload"]["metaChanged"] = True
change["payload"]["changedDayIds"] = [str(UUID(int=i)) for i in range(1, 121)]
check({"$ref": "#/components/schemas/Change"}, change["payload"])
socket.validate(change)
assert len(json.dumps(change).encode()) > 4096  # 실제 송신은 PLAN_HEAD로 축소한다.
change["payload"]["changedDayIds"].append(str(UUID(int=121)))
assert not socket.is_valid(change)

c1, c2, c3 = (examples[f"C{i}"] for i in range(1, 4))
for cmd in [c1["request"], c2["request"], c2["afterConfirmation"], c3["retry"],
            examples["shift"], examples["resize"], examples["emptyDay"]]:
    check({"$ref": "#/components/schemas/Command"}, cmd)
check({"$ref": "#/components/schemas/Error"}, c2["response"])
assert c2["status"] == 409 and c2["afterConfirmation"]["opId"] != c2["request"]["opId"]
assert c3["retry"] == c1["request"] and c3["receipt"] == c1["response"]


def success(name):
    return operations[name]["responses"]["200"]["content"]["application/json"]


for key in ["before", "after"]:
    check(success("readPlan")["schema"], c1[key])
check(success("editPlan")["schema"], c1["response"])
preview = examples["preview"]
assert preview["request"] == c1["request"]
assert preview["response"] == success("previewPlan")["example"]
before, after = (c1[key]["data"] for key in ["before", "after"])
assert success("readPlan")["example"]["data"] == before
assert before["expiresAt"] is None and after["expiresAt"] is None
live = success("listMyPlans")["example"]["data"]["items"][0]
assert live["planId"] == before["meta"]["planId"] and live["roomId"] == before["roomId"]
assert before["meta"]["planRevision"] == preview["response"]["data"]["atRevision"] == 41
assert after["meta"]["planRevision"] == c1["response"]["data"]["planRevision"] == 42
assert c1["request"]["expectedDayVersions"] == {d["dayId"]: d["dayVersion"] for d in before["days"]}
assert {d["dayId"]: d["dayVersion"] + 1 for d in before["days"]} == {
    d["dayId"]: d["dayVersion"] for d in after["days"]}


def inspect(page):
    visits = {}
    for day, summary in zip(page["days"], page["summary"]):
        assert summary == {k: day[k] for k in summary}
        stops, legs, total = day["stops"], day["legs"], day["totals"]
        assert total["stopCount"] == len(stops)
        assert total["stayMin"] == sum(s["stayMin"] for s in stops)
        assert total["knownTravelMin"] == sum(l["travelMin"] for l in legs)
        assert total["costKrw"] == sum(s["costKrw"] or 0 for s in stops)
        assert total["costCount"] == sum(s["costKrw"] is not None for s in stops)
        assert len(legs) == max(0, len(stops) - 1)
        wait = 0
        for pos, stop in enumerate(stops):
            assert stop["position"] == pos + 1 and stop["stopId"] not in visits
            assert stop["departureMin"] == stop["arrivalMin"] + stop["stayMin"]
            visits[stop["stopId"]] = (stop["placeId"], stop["memo"], stop["costKrw"])
            if pos:
                prev, leg = stops[pos-1], legs[pos-1]
                assert (prev["stopId"], stop["stopId"]) == (leg["fromStopId"], leg["toStopId"])
                earliest = prev["departureMin"] + leg["travelMin"]
                if stop["fixedStartMin"] is not None:
                    assert earliest <= stop["arrivalMin"] == stop["fixedStartMin"]
                    wait += stop["arrivalMin"] - earliest
                else:
                    assert earliest == stop["arrivalMin"]
            else:
                fixed = stop["fixedStartMin"]
                assert stop["arrivalMin"] == (600 if fixed is None else fixed)
        assert total["waitMin"] == wait
    return visits


assert inspect(before) == inspect(after)
days = preview["response"]["data"]["days"]
assert len(days) == len(after["days"]) == 2
for day, projected in zip(after["days"], days):
    assert projected["dayId"] == day["dayId"] and projected["totals"] == day["totals"]
    assert projected["visits"] == [dict(visitKey=s["stopId"], arrivalMin=s["arrivalMin"],
                                        departureMin=s["departureMin"]) for s in day["stops"]]
review = success("reviewPlan")["example"]["data"]
assert review["days"] == after["days"] and review == success("getExport")["example"]["data"]["snapshot"]
assert review["totals"]["stayMin"] + review["totals"]["knownTravelMin"] == 270
print(f"OK: {len(operations)} operations, {count} media examples, C1–C3, preview, range, empty day, WS and focus")

# C23은 C1에 예약이 한 곳 더 있는 독립된 두 브라우저용 시나리오다.
c23 = json.loads((root / "schedule-c23.json").read_text())
for key in ("before", "remote"):
    check(success("readPlan")["schema"], c23[key])
    inspect(c23[key]["data"])
for key in ("preview", "stale", "conflict", "alternative"):
    pair = c23[key]
    check({"$ref": "#/components/schemas/PreviewCommand"}, pair["request"])
    check({"$ref": "#/components/schemas/Command"}, pair["request"])
    if pair["status"] == 200:
        check(success("previewPlan")["schema"], pair["response"])
    else:
        check({"$ref": "#/components/schemas/Error"}, pair["response"])
assert c23["stale"]["request"] == c23["preview"]["request"]
assert c23["stale"]["status"] == 409 and c23["conflict"]["status"] == 422
print("OK: C23 readPlan, previewPlan, editPlan, 409 and 422")
