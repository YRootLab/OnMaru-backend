# Implementation Waves, Rollout & Rollback

## 경계

- Workflow presentation/required contract: `.github/workflows/ci.yml`, `scripts/ci/`, 관련 source contract tests.
- Module catalog/graph: `.github/benchmark-modules.yml`, Gradle settings/build logic, Toolkit interface.
- Evidence: Actions artifact, JUnit XML, benchmark collector.

## Waves

| Wave | 범위 | 의존성 | 검증/승격 |
|---|---|---|---|
| WAVE-1 | bilingual job/step naming, script/test filename rename, docs | 없음 | YAML/static checks, contract tests, required `verify` identity 유지 |
| WAVE-2 | deterministic affected plan, reverse dependency selection, full fallback, required execution | WAVE-1 | unit and workflow contract tests; catalog drift gate |
| WAVE-3 | exact SHA/catalog evidence and shadow/full mismatch comparison | WAVE-2 | same-SHA full regression comparisons; thresholds [미지정] |
| WAVE-4 | CI runtime, cache and Spring/PostgreSQL layer measurements | WAVE-3 | repeated same-environment samples |

현재 branch는 WAVE-2 실행 경로 변경을 준비 중이다. 성능 계측과 동일 SHA 비교는 후속 작업이다.

## Rollout / rollback

PR은 catalog 기반 선택 task를 required Backend Tests에서 실행한다. 공통 build/CI/schema, 미분류 경로와 empty input은 full suite로 돌아간다. Spring API 직접 변경 및 develop/master full run은 전체 regression을 유지한다. compiler가 잘못되면 기존 full mode로 fail closed 한다. `verify` 이름과 job identity는 그대로다.
