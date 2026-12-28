"""Compare a saved Spring /v3/api-docs export. Route equality does not prove DTO compatibility."""
import json
from pathlib import Path
import sys

spec = json.loads(Path(__file__).with_name("planner-room.openapi.json").read_text())
runtime = json.loads(Path(sys.argv[1]).read_text())["paths"]
prefix = spec["servers"][0]["url"]
print("|작업|경로|Spring REST 대조|")
print("|---|---|---|")
for path, methods in spec["paths"].items():
    for method, op in methods.items():
        if path.endswith("/ws"):
            status = "WS 별도 확인"
        elif method in runtime.get(prefix + path, {}):
            status = "기존 경로 · DTO 확인 필요"
        else:
            status = "경로 없음"
        print(f"|{op['operationId']}|{method.upper()} {path}|{status}|")

expected = {(prefix + path, method) for path, methods in spec["paths"].items()
            if not path.endswith("/ws") for method in methods}
actual = {(path, method) for path, methods in runtime.items()
          if any(path == prefix + root or path.startswith(prefix + root + "/")
                 for root in ("/map-rooms", "/trip-plans", "/me/trip-plans", "/me/trip-plan-exports",
                              "/me/diary-jobs", "/planner"))
          and not path.endswith("/ws") for method in methods
          if method in ("get", "post", "put", "delete", "patch")}
if expected != actual:
    raise SystemExit(f"Spring 누락 {sorted(expected - actual)} / 계약 누락 {sorted(actual - expected)}")
