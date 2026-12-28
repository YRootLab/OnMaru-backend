# /// script
# requires-python = ">=3.11"
# dependencies = ["h3==4.5.1"]
# ///
"""합성 장소로 격자 소속과 응답 상한을 비교한다. API 지연 시간은 측정하지 않는다."""
import math
import random
from collections import defaultdict

import h3

CAP = 60
SEED = 1003
WEST, SOUTH = 127.13, 35.80
WIDTH, HEIGHT = 0.04, 0.03
SCALE = math.nextafter(max(WIDTH, HEIGHT), math.inf) / math.isqrt(CAP)


def group(points, bbox, strategy):
    w, s, e, n = bbox
    step = math.nextafter(max(e - w, n - s), math.inf) / math.isqrt(CAP)
    groups = defaultdict(set)
    for pid, (lng, lat) in points.items():
        if not (w <= lng <= e and s <= lat <= n):
            continue
        if strategy == "moving":
            key = (math.floor((lng - w) / step), math.floor((lat - s) / step))
        elif strategy == "fixed":
            key = (math.floor((lng - WEST) / SCALE), math.floor((lat - SOUTH) / SCALE))
        else:
            key = h3.latlng_to_cell(lat, lng, strategy)
        groups[key].add(pid)
    return groups


def replay(points, boxes, strategy):
    previous = {}
    prior_groups = {}
    changes = shared = peak = unchanged = repeated = 0
    for box in boxes:
        groups = group(points, box, strategy)
        current = {pid: cell for cell, members in groups.items() for pid in members}
        assert len(current) == sum(map(len, groups.values()))
        w, s, e, n = box
        assert current.keys() == {pid for pid, (x, y) in points.items()
                                  if w <= x <= e and s <= y <= n}
        overlap = current.keys() & previous.keys()
        shared += len(overlap)
        changes += sum(current[k] != previous[k] for k in overlap)
        peak = max(peak, len(groups))
        common = groups.keys() & prior_groups.keys()
        repeated += len(common)
        unchanged += sum(groups[key] == prior_groups[key] for key in common)
        previous = current
        prior_groups = groups
    return changes, shared, peak, unchanged, repeated


def main():
    rng = random.Random(SEED)
    points = {i: (WEST + rng.random() * WIDTH * 2, SOUTH + rng.random() * HEIGHT)
              for i in range(2400)}
    boxes = [(WEST + i * WIDTH / 20, SOUTH, WEST + i * WIDTH / 20 + WIDTH, SOUTH + HEIGHT)
             for i in range(21)]
    results = {s: replay(points, boxes, s) for s in ["moving", "fixed", 8]}
    for strategy, (changed, shared, peak, unchanged, repeated) in results.items():
        print(f"{strategy}: {changed}/{shared} ({changed/shared:.2%}), max={peak}, "
              f"same members for repeated keys={unchanged}/{repeated}")
        assert peak <= CAP
        assert unchanged < repeated  # 같은 키여도 경계에서 장소 구성이 바뀐다.
    assert len({r[1] for r in results.values()}) == 1
    assert results["moving"][0] > 0 and results["fixed"][0] == results[8][0] == 0
    # 중심점이 화면 밖인 셀의 장소와 bbox 경계, 동일 위치의 재방문 후보를 구분한다.
    x, y = WEST, SOUTH
    tiny = (x, y, x + 0.00001, y + 0.00001)
    boundary = {1: (x, y), 2: (x, y), 3: (tiny[2], tiny[3]), 4: (x - 0.00001, y)}
    assert set().union(*group(boundary, tiny, 8).values()) == {1, 2, 3}
    cy, cx = h3.cell_to_latlng(h3.latlng_to_cell(y, x, 8))
    assert not (x <= cx <= tiny[2] and y <= cy <= tiny[3])
    # 너무 촘촘한 경우 상위 해상도 후보를 원 좌표로 다시 계산한다.
    assert len(group(points, boxes[0], 9)) > CAP
    assert len(group(points, boxes[0], 8)) <= CAP
    # 기존 각 변 25% 확장, 받은 폭의 20%를 양쪽에서 제외하는 재사용 조건
    assert math.isclose((1 + 2 * .25) * (1 - 2 * .20), .90)
    assert (1 + 2 * .25) * (1 - 2 * .10) > 1
    print("boundary, density fallback and padding checks passed")


if __name__ == "__main__":
    main()
