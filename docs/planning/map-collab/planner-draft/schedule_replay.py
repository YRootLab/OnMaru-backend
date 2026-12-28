"""여행 플랜 설계 검증용. 실제 서버·외부 길찾기·브라우저는 호출하지 않는다."""
import json
from copy import deepcopy
from pathlib import Path
from random import Random

ROOT = Path(__file__).parent
EXAMPLES = json.loads((ROOT / "examples.json").read_text())
END = 1440


class Late(Exception):
    def __init__(self, stop_id, earliest, deadline):
        self.details = dict(stopId=stop_id, earliestMin=earliest, deadlineMin=deadline,
                            lateByMin=earliest - deadline)


def schedule(stops, travel):
    """정답 비교용 순방향 계산. 미정 구간은 이후 고정 시각에서 다시 시작한다."""
    assert len(travel) == max(0, len(stops) - 1)
    visits, wait, end = [], 0, None
    for i, stop in enumerate(stops):
        fixed = stop["fixedStartMin"]
        if i == 0:
            start = 600 if fixed is None else fixed
        elif end is None or travel[i-1] is None:
            start, wait = fixed, None
        else:
            earliest = end + travel[i-1]
            start = earliest if fixed is None else fixed
            if start < earliest:
                raise Late(stop["stopId"], earliest, start)
            if wait is not None:
                wait += start - earliest
        end = None if start is None else start + stop["stayMin"]
        if end is not None and end > END:
            raise Late(stop["stopId"], end, END)
        visits.append(dict(visitKey=stop["stopId"], arrivalMin=start, departureMin=end))
    totals = dict(stopCount=len(stops), stayMin=sum(s["stayMin"] for s in stops),
                  knownTravelMin=sum(t for t in travel if t is not None),
                  unknownLegCount=travel.count(None), waitMin=wait,
                  costKrw=sum(s["costKrw"] or 0 for s in stops),
                  costCount=sum(s["costKrw"] is not None for s in stops))
    return dict(visits=visits, totals=totals)


def project(day):
    return dict(dayId=day["dayId"], **schedule(day["stops"], [l["travelMin"] for l in day["legs"]]))


def stop(key, stay, fixed=None):
    return dict(stopId=key, stayMin=stay, fixedStartMin=fixed, costKrw=None)


def insertion(stops, travel, i, visit, incoming, outgoing):
    # i는 새 방문 앞에 남는 기존 방문 수다. 기존 직행 구간은 제거한다.
    return (stops[:i] + [visit] + stops[i:],
            travel[:max(0, i-1)] + ([incoming] if i else [])
            + ([outgoing] if i < len(stops) else []) + travel[i:])


def latest_starts(stops, travel):
    """기존 일정이 유효하고 모든 이동 시간이 확인된 경우에만 호출한다."""
    latest = [None] * len(stops)
    for i in reversed(range(len(stops))):
        deadline = END if i == len(stops)-1 else latest[i+1] - travel[i]
        bound = deadline - stops[i]["stayMin"]
        fixed = stops[i]["fixedStartMin"]
        if fixed is not None:
            assert fixed <= bound
        latest[i] = bound if fixed is None else fixed
    return latest


def fit(visits, latest, i, visit, incoming, outgoing):
    """앞뒤 경계만 비교한다. 자유 시작의 새 장소 한 곳을 넣는 실험이다."""
    assert visit["fixedStartMin"] is None
    if (i and incoming is None) or (i < len(visits) and outgoing is None):
        return None
    start = visits[i-1]["departureMin"] + incoming if i else 600
    deadline = latest[i] - outgoing if i < len(visits) else END
    return deadline - (start + visit["stayMin"])


def jeonju():
    case = EXAMPLES["C1"]
    first, second = deepcopy(case["before"]["data"]["days"])
    village = first["stops"].pop()
    first["legs"].pop()
    gate, market = second["stops"]
    assert village["stopId"] == case["request"]["operations"][0]["stopId"]
    second["stops"].append(village)
    second["legs"].append(case["request"]["operations"][0]["incomingLeg"])
    assert [project(first), project(second)] == EXAMPLES["preview"]["response"]["data"]["days"]
    market["stayMin"] += 20
    assert project(second)["visits"][-1]["arrivalMin"] == 670  # C2
    tea = stop("tea", 40, 740)
    for duration, slack in ((60, 10), (80, -10)):
        market["stayMin"] = duration
        base = [gate, market, tea]
        travel = [10, 10]
        visits = schedule(base, travel)["visits"]
        latest = latest_starts(base, travel)
        assert fit(visits, latest, 2, village, 10, 20) == slack
        try:
            result = schedule(*insertion(base, travel, 2, village, 10, 20))
            assert slack == 10 and result["totals"]["waitMin"] == 10
        except Late as error:
            assert slack == -10 and error.details == dict(
                stopId="tea", earliestMin=750, deadlineMin=740, lateByMin=10)
    alternative = schedule(*insertion(base, travel, 3, village, 10, None))
    assert alternative["visits"][-1] == dict(visitKey=village["stopId"], arrivalMin=790, departureMin=850)
    assert fit(visits, latest, 2, village, None, 20) is None
    unknown = schedule(*insertion(base, travel, 2, village, None, 20))
    assert unknown["totals"]["waitMin"] is None and unknown["visits"][2]["arrivalMin"] is None
    assert unknown["visits"][3]["arrivalMin"] == 740
    assert schedule([stop("end", 10, 1430)], [])["visits"][0]["departureMin"] == END
    print("C1/C2 + reservation: slack +10 -> -10 min, alternative 13:10-14:10")


def check_fixture():
    """C23의 마지막 방문 이동을 실제 요청 필드로 다시 계산해 목업과 대조한다."""
    fixture = json.loads((ROOT / "schedule-c23.json").read_text())
    for key in ("preview", "stale", "conflict", "alternative"):
        page = fixture["before" if key == "preview" else "remote"]["data"]
        src, dst = deepcopy(page["days"])
        case = fixture[key]
        cmd, resp = case["request"], case["response"]
        op, = cmd["operations"]
        assert op["fromDayId"] == src["dayId"] and op["toDayId"] == dst["dayId"]
        if cmd["expectedDayVersions"] != {d["dayId"]: d["dayVersion"] for d in (src, dst)}:
            assert case["status"] == 409 and resp["code"] == "DAY_VERSION_CONFLICT"
            assert resp["details"]["currentRevision"] == page["meta"]["planRevision"]
            continue
        visit = src["stops"].pop()
        src["legs"].pop()
        assert visit["stopId"] == op["stopId"] and visit["stopVersion"] == op["expectedStopVersion"]
        ids = [s["stopId"] for s in dst["stops"]] + [None]
        i = ids.index(op["anchor"]["afterStopId"]) + 1
        assert ids[i] == op["anchor"]["beforeStopId"]
        try:
            result = schedule(*insertion(dst["stops"], [l["travelMin"] for l in dst["legs"]],
                                         i, visit, op["incomingLeg"]["travelMin"],
                                         (op["outgoingLeg"] or {}).get("travelMin")))
        except Late as error:
            assert case["status"] == 422 and resp["code"] == "INVALID_SCHEDULE"
            assert error.details.items() <= resp["details"].items()
        else:
            assert case["status"] == 200
            assert resp["data"] == dict(atRevision=page["meta"]["planRevision"], opId=cmd["opId"],
                                        days=[project(src), dict(dayId=dst["dayId"], **result)])
    print("C23: preview 200, stale 409, conflict 422, alternative 200")


def compare():
    # 타당성만 비교한다. 결과표·비용·대기는 선택한 후보를 순방향으로 다시 계산한다.
    rng = Random(1003)
    candidate = stop("new", 60)
    for lengths in ([5] * 59 + [4], [0] * 50 + [30] * 9 + [29]):
        gaps = valid = prefix = reference = 0
        for n in lengths:
            stops, travel, end = [], [], 540
            for j in range(n):
                if j:
                    travel.append(rng.randint(0, 8))
                    end += travel[-1]
                fixed = j % 4 == 0
                if fixed:
                    end += rng.randint(0, 60)
                stay = rng.randint(5, 16)
                stops.append(stop(str(j), stay, end if fixed else None))
                end += stay
            visits = schedule(stops, travel)["visits"]
            latest = latest_starts(stops, travel)
            prefix += 2*n
            for i in range(n+1):
                incoming, outgoing = rng.randint(0, 20), rng.randint(0, 20)
                slack = fit(visits, latest, i, candidate, incoming, outgoing)
                try:
                    schedule(*insertion(stops, travel, i, candidate, incoming, outgoing))
                    ok = True
                    reference += n+1
                except Late as error:
                    key = error.details["stopId"]
                    reference += i+1 if key == "new" else int(key)+1+(int(key) >= i)
                    ok = False
                assert ok == (slack >= 0), (n, i, slack)
                gaps += 1
                valid += ok
        assert sum(lengths) == 299 and gaps == 359
        print(f"days=60 stops=299 gaps={gaps} feasible={valid} mismatches=0 "
              f"forward visit checks={reference} precompute visits={prefix} gap checks={gaps}")


if __name__ == "__main__":
    jeonju()
    check_fixture()
    compare()
