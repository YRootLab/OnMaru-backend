"""FE 패키지의 작업 목록을 계약에서 재생성한다."""
import json
from pathlib import Path

base = Path(__file__).parent
spec = json.loads((base / "planner-room.openapi.json").read_text())

def shape(content):
    s = content.get("application/json", {}).get("schema", {})
    return s.get("$ref", "").split("/")[-1] or ", ".join(s.get("properties", {})) or ("파일" if content and not s else "상세 명세" if s else "—")

rows = ["# 여행 플래너 API · " + spec["info"]["version"], "",
        "기본 경로는 /api/v1이다. 필수 항목은 *로 표시한다. 공통 세션과 본문 필드 제약은 [Swagger](swagger.html)에서 확인한다. WS는 연결 후 별도 메시지 계약을 따른다.", "",
        "|작업|메서드와 경로|쿼리·헤더|본문|성공 상태와 응답 모델|", "|---|---|---|---|---|"]
for path, group in spec["paths"].items():
    for method, op in group.items():
        params = ", ".join(p["name"] + ("*" if p.get("required") else "") for p in (spec["components"]["parameters"][v["$ref"].split("/")[-1]] if "$ref" in v else v for v in op.get("parameters", [])) if p["in"] != "path")
        request = shape(op.get("requestBody", {}).get("content", {}))
        result = ", ".join(k+" "+shape(v.get("content", {})) for k,v in op["responses"].items() if k.startswith("2") or k in ("101","304"))
        rows.append(f"|{op['operationId']}|{method.upper()} {path}|{params}|{request}|{result}|")
(base / "api-index.md").write_text("\n".join(rows)+"\n")
