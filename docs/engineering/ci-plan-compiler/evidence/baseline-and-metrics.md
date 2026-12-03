# Evidence & Baseline Metrics: CI Plan Compiler

> 수치가 확인되지 않은 항목은 목표값이나 측정값으로 꾸미지 않는다.

## 기준선

| 관측 | 값/상태 | 근거와 범위 |
|---|---|---|
| Workflow | `CI` | `.github/workflows/ci.yml` |
| Backend job | 현재 `java`, 화면명 변경 후 `Backend Tests · 백엔드 전체 회귀 테스트` | 내부 ID 유지, 고정 Gradle task set 실행 |
| 모듈 영향 계획 | shadow job에서 산출 | PR backend 변경 때 plan artifact만 생성, tests 미실행, verify needs에 없음 |
| 기준선 collector | `verify` 이름으로 aggregator 식별 | `scripts/benchmark/ci-run-collector.mjs` |
| 성능 전후 비교 | 이번 표시명 변경으로 측정하지 않음 | 작업 자체는 명칭/문서만 변경 |
| 영향 테스트 절감률 | 미측정 | required affected plan이 아직 미구현 |

기존 CI 성능 수치는 별도 측정 경계와 표본을 가진 보고서에 보존한다. 이 문서의 명칭 변경 성과로 재해석하지 않는다.

## 이후 수집할 지표

- 동일 commit, runner image, Java/Gradle, cache condition을 기록한 required check wall time의 median/p95와 표본 수.
- 선택 task 수 / 전체 task 수, 선택 test 수 / 실행 test 수, full fallback 빈도와 사유.
- affected plan의 실행 task와 이후 full regression 결과 불일치(false negative) 건수. 최초 구현만으로 0건이 증명되었다고 보지 않는다.
- job별 queue/setup/Gradle/test/evidence 시간은 evidence가 제공하는 범위 내에서 분리.

정량 목표, 기간, 표본 수와 acceptable p95는 [미지정 Unassigned]이며 baseline 수집 후 승인해야 한다.
