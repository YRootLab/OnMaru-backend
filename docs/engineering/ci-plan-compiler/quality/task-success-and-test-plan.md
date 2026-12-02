# Task Success, Acceptance & Failure Defense

## 성공 기준

- REQ-01 표시명은 검증 목적을 영어 개념과 한국어로 설명하고 내부 ID를 보존한다.
- REQ-02 `verify` required check 이름과 aggregator 동작은 유지한다.
- REQ-03 단계 plan은 변경 경로부터 결과까지 선택 이유·입출력을 보존한다.
- REQ-04 selector/catalog/graph가 불완전하면 전체 검증을 고른다.
- REQ-05 affected 계획은 full regression과 shadow 비교 및 false-negative 측정 전 required가 되지 않는다.
- REQ-06 성능 주장은 동일 SHA/환경 및 표본이 있는 측정만 허용한다.

## Acceptance Criteria

| ID | Given | When | Then |
|---|---|---|---|
| REQ-01 | Actions workflow | 이름 변경 적용 | 목적형 bilingual 이름, stable job ID 유지 |
| REQ-02 | protected `verify` | 결과 집계 | 기존 check context를 유지하고 실패/skip을 판정 |
| REQ-03 | 변경 파일 목록과 module catalog | plan compiler 수행 | 선택 모듈·task·이유 및 SHA가 artifact에 기록 |
| REQ-04 | unknown path, graph error, empty selection, shared change | planning | affected-only 실행 금지, full suite 선택 |
| REQ-05 | shadow plan과 full test 증거 | promotion review | 불일치가 해결되고 승인 전까지 shadow 유지 |
| REQ-06 | benchmark 비교 | 성과 보고 | n, 환경, metric boundary, median/p95 명시 |

## FAIL

| ID | 위험 | 방어 |
|---|---|---|
| FAIL-01 | 모듈 mapping 누락으로 테스트 빠짐 | unknown→full fallback; shadow mismatch 검사 |
| FAIL-02 | dependency edge 역방향 전파 누락 | graph/catalog drift 검증과 fixture |
| FAIL-03 | verify identity 변경으로 보호 규칙 깨짐 | 이름 고정, workflow contract assertion |
| FAIL-04 | rename/deletion 경로 미처리 | base/head diff fixture, unresolved path→full |
| FAIL-05 | 성능 수치 오해 | 단위/표본/환경 없으면 claim 금지 |
| FAIL-06 | 취소/skip 결과를 성공으로 처리 | required verdict에서 enabled check 결과를 fail closed 판정 |

수치 SLO와 승격 표본 기준은 [미지정 Unassigned]. 테스트 실행은 코드 구현 PR에서 수행하며 이 문서 생성 시에는 수행하지 않았다.
