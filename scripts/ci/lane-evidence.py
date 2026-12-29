"""Reassemble the existing CI evidence without transferring suite logs or inputs."""
import json
import os
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

GRADLE = Path("build/ci-performance/gradle-task-events.json")
SCHEMA = "onmaru-ci-layer-events/1.0"


def collect():
    target = Path("build/lane")
    target.mkdir(parents=True, exist_ok=True)
    suites, events = {}, []
    for root in ("apps", "modules", "adapters"):
        for path in sorted(Path(root).glob("*/build/test-results/test/TEST-*.xml")):
            attrs = ET.parse(path).getroot().attrib
            suites[str(path)] = {k: attrs[k] for k in
                                 ("tests", "skipped", "errors", "failures", "time")}
        for path in Path(root).glob("*/build/ci-performance/layer-events-*.json"):
            events.extend(json.loads(path.read_text())["events"])
    report = dict(lane=os.environ["CI_LANE"], suites=suites, events=events,
                  tasks=json.loads(GRADLE.read_text())["tasks"])
    (target / "summary.json").write_text(json.dumps(report, indent=2))
    for name in sorted(suites, key=lambda k: -float(suites[k]["time"]))[:10]:
        print(suites[name]["time"], name)


def merge():
    expected = set(json.loads(os.environ["EXPECTED"]))
    target = Path("apps/ci-summary")
    target.mkdir(parents=True, exist_ok=True)
    seen, events, tasks = set(), [], []
    for path in sorted(Path("build/lanes").glob("*/summary.json")):
        data = json.loads(path.read_text())
        expected.remove(data["lane"])
        tasks.extend(data["tasks"])
        events.extend(data["events"])
        if data["lane"] != "all" and not any(k.startswith("apps/spring-api/") for k in data["suites"]):
            raise ValueError(f"Empty Spring lane {path}")
        for key, attrs in data["suites"].items():
            if key in seen:
                raise ValueError(f"Duplicate suite {key}")
            seen.add(key)
            ET.ElementTree(ET.Element("testsuite", attrs)).write(target / f"TEST-{len(seen)}.xml")
    if expected:
        raise ValueError(f"Missing lanes {expected}")
    GRADLE.parent.mkdir(parents=True, exist_ok=True)
    GRADLE.write_text(json.dumps(dict(schema=SCHEMA, tasks=tasks)))
    (target / "layer-events-1.json").write_text(json.dumps(dict(schema=SCHEMA, events=events)))


if __name__ == "__main__":
    {"collect": collect, "merge": merge}[sys.argv[1]]()
