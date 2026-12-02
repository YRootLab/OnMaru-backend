# Workflow & Test Plan Contracts: CI Plan Compiler

## 현재 workflow contract [확인됨]

- Workflow display name `CI` 유지.
- 내부 IDs `plan`, `hygiene`, `java`, `contract`, `ai`, `affected-plan-shadow`, `verify` 유지.
- `verify` job name을 별도 지정하지 않는다. 보호 규칙과 collector가 이 이름에 의존한다.
- outputs와 `needs` graph는 이 PR에서 변경하지 않는다.
- 표시명은 영어 개념 · 한국어 목적 형식. 실제 job/step mapping은 root PRD와 `.github/workflows/ci.yml` 참조.

## 향후 Test Plan artifact [제안]

계약 필드 초안: `schema_version`, `base_sha`, `head_sha`, `changed_paths`, `direct_modules`, `affected_modules`, `selected_tasks`, `test_types`, `fallback_reason`, `catalog_version`, `plan_digest`. 이 구조는 아직 runtime schema로 구현되지 않았다.

필수 보장: exact SHA 바인딩, 결정적 정렬/직렬화, 선택 이유 기록, 모르는 파일/graph 오류에서 full fallback, 선택 task와 실제 실행 task 비교, artifact 안에 비밀정보 없음.

외부 API/DB 변경: 없음. CI artifact와 GitHub Actions outputs는 workflow 내부 경계다.
