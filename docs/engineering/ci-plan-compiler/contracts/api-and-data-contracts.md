# Workflow & Test Plan Contracts: CI Plan Compiler

## 현재 workflow contract [확인됨]

- Workflow display name `CI` 유지.
- 내부 IDs `plan`, `hygiene`, `java`, `contract`, `ai`, `verify` 유지.
- `verify` job name을 별도 지정하지 않는다. 보호 규칙과 collector가 이 이름에 의존한다.
- `plan` output `changed_files`와 Java job의 `plan_mode` output을 사용한다. `verify`의 required needs graph는 유지한다.
- 표시명은 영어 개념 · 한국어 목적 형식. 실제 job/step mapping은 root PRD와 `.github/workflows/ci.yml` 참조.

## Test Plan runtime contract [구현]

현재 JSON fields: `version`, `mode`, `reason`, `changed_files`, `selected_modules`, `gradle_tasks`, `ai_tests`. Exact SHA, catalog digest, test types, plan digest는 아직 포함하지 않는다.

필수 보장: catalog 누락·빈 변경·공통 경로·미분류 코드 경로는 full fallback, 소비자→dependency 방향을 역전파해 affected consumers를 포함한다. 현재 계획 JSON은 Actions artifact로 업로드하지 않는다.

외부 API/DB 변경: 없음. CI artifact와 GitHub Actions outputs는 workflow 내부 경계다.
