# CI Plan Compiler · 변경 영향 기반 검증 계획 (`ci-plan-compiler`)

| 항목 | 내용 |
|---|---|
| 구분 | Engineering Initiative |
| 패키지 경로 | `docs/engineering/ci-plan-compiler/` |
| 문서 상태 | In Review · 표시명 변경은 구현 diff, 영향 테스트 compiler는 설계/후속 작업 |
| 관련 Issue / PR | Issue [#867](https://github.com/YRootLab/OnMaru-backend/issues/867); PR [#920](https://github.com/YRootLab/OnMaru-backend/pull/920) |
| 갱신일 | 2026-12-02 |

## 핵심 요약

Git diff를 모듈·의존 그래프·테스트 계약으로 컴파일해 필요한 검증을 고르고, 불확실하면 전체 검증으로 안전하게 돌아가는 CI 구조를 설계한다. 이번 변경은 Actions의 job/step 표시명을 영어 개념과 한국어 설명으로 개선했다. 영향 모듈 계획은 현재 shadow이며 필수 테스트 실행 경로에 연결되지 않았다.

## 진입 문서

- 정본: [`prd.md`](./prd.md)
- 시각화: [`prd.html`](./prd.html)

## 근거 디렉터리 (읽는 순서)

| 상태 | 폴더 | 용도 | 문서 |
|---|---|---|---|
| [x] | reasoning | 문제 원인과 결정 | [decision-log.md](./reasoning/decision-log.md) |
| [x] | evidence | 검증된 현황과 미측정 지표 | [baseline-and-metrics.md](./evidence/baseline-and-metrics.md) |
| [x] | experience | 개발자/리뷰어 시나리오 및 pipeline flow | [scenarios-and-wireframes.md](./experience/scenarios-and-wireframes.md) |
| [x] | contracts | 현재 workflow identity와 향후 plan contract | [api-and-data-contracts.md](./contracts/api-and-data-contracts.md) |
| [x] | quality | 요구사항, 수용 기준, fail-closed 방어 | [task-success-and-test-plan.md](./quality/task-success-and-test-plan.md) |
| [x] | delivery | 독립 실행 가능한 구현 wave와 승격 gate | [implementation-waves.md](./delivery/implementation-waves.md) |
| [x] | references | 저장소 코드와 외부 규칙 | [context-and-links.md](./references/context-and-links.md) |

[x] 사실과 제안 상태 구분  [x] 수치의 표본/환경 명시  [x] `prd-deck.json` 기반 HTML 생성  [ ] GitHub PR 연결
