"""Check isolated successful response samples. Never print secrets or bodies."""
import json, pathlib, re, sys
from jsonschema import Draft202012Validator, FormatChecker
docs=pathlib.Path(__file__).resolve().parents[3]
spec=json.loads((docs/"domains/journey/features/realtime-planner/contracts/planner-room.openapi.json").read_text())
routes={(method.upper(),re.sub(r'{[^}]+}','@',url[1:])):op for url,ops in spec['paths'].items() for method,op in ops.items() if not url.endswith('/ws')}
failed=set()
seen=set()
for file in pathlib.Path(sys.argv[1]).glob("*.json"):
    row=json.loads(file.read_text())
    m,p,status=row["key"].split()
    if (m,p) not in routes: continue
    seen.add((m,p))
    op=routes[m,p]
    if status not in op["responses"]:
        print("STATUS",op["operationId"],status)
        failed.add((m,p))
        continue
    if status=="204": continue
    if op["operationId"] in ("getDiaryArt","getSharedIllustration"):
        if row["mime"] not in op["responses"][status]["content"] or not 0<row["bytes"]<=3145728:
            failed.add((m,p))
        continue
    schema=op["responses"][status]["content"]["application/json"]["schema"]
    for err in list(Draft202012Validator(dict(schema,components=spec['components'])).iter_errors(row["body"]))[:4]:
        print("MISMATCH",op["operationId"],err.json_path,err.validator, str(err.validator_value)[:65])
        failed.add((m,p))
print("Missing successes",sorted(routes.keys()-seen))
print("Pass",len(seen-failed),"of",len(routes))
sys.exit(int(bool(failed)))
