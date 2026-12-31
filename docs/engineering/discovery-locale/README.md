# K-마루 조회와 다국어 응답 비용 (`discovery-locale`)

| 항목 | 내용 |
| :--- | :--- |
| **구분** | Engineering Initiative (`engineering`) |
| **패키지 경로** | `docs/engineering/discovery-locale/` |
| **문서 상태** | `로컬 검증 · 운영 미반영` |
| **관련 Issue / PR** | `BE #843 · FE #762` |
| **최종 갱신일** | `2026-12-31` |

## 1. 핵심 진입점 (Primary Artifacts)

- **정본 통합 PRD (Git 리뷰 · `spec-to-issues` 연동용)**: [`prd.md`](./prd.md)
- **인터랙티브 시각화 PRD (오프라인 정독)**: [`prd.html`](./prd.html)

## 2. 하위 디렉터리 의미 및 작성 가이드 (읽는 순서)

| 순서 | 디렉터리 | 의미 및 담기는 정보 | 기본 문서 | 상태 |
| :---: | :--- | :--- | :--- | :---: |
| 1 | [`reasoning/`](./reasoning/) | **Why · 배경과 결정**: `grill-me`/브레인스토밍 문답, 회의록, 대안 비교(ADR) | [`decision-log.md`](./reasoning/decision-log.md) | `[x]` |
| 2 | [`evidence/`](./evidence/) | **Data · 객관적 근거**: 현행 병목 측정치, 벤치마크, 쿼리 플랜, 리서치 수치 | [`baseline-and-metrics.md`](./evidence/baseline-and-metrics.md) | `[x]` |
| 3 | [`experience/`](./experience/) | **UX & Flow · 경험 설계**: 페르소나, 시나리오, Use Case, 상태별 와이어프레임 & Flow | [`scenarios-and-wireframes.md`](./experience/scenarios-and-wireframes.md) | `[x]` |
| 4 | [`contracts/`](./contracts/) | **Interface · 기술 계약**: 상세 API 요청·응답·에러, DB ERD/DDL, 이벤트 스키마 | [`api-and-data-contracts.md`](./contracts/api-and-data-contracts.md) | `[x]` |
| 5 | [`quality/`](./quality/) | **Task Success · 품질 게이트**: 목표 KPI/SLO, 수용 기준(AC), 동시성·장애 방어, 테스트 | [`task-success-and-test-plan.md`](./quality/task-success-and-test-plan.md) | `[x]` |
| 6 | [`delivery/`](./delivery/) | **Execution · 실행과 배포**: 모듈 경계, 병렬 구현 Wave, 마이그레이션·롤백·관측성 | [`implementation-waves.md`](./delivery/implementation-waves.md) | `[x]` |
| 참고 | [`references/`](./references/) | **Context · 참고 자료**: 레거시 코드베이스 탐색 노트, 외부 논문·기술 레퍼런스 | [`context-and-links.md`](./references/context-and-links.md) | `[x]` |

문서 체크는 근거 정리 상태다. 운영 검증은 남아 있다. [요구사항](prd.md) · [읽기판](prd.html) · [실험](evidence/baseline-and-metrics.md)
