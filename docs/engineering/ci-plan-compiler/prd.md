# PRD: CI Plan Compiler · 변경 영향 기반 검증 계획

> **패키지 경로**: `docs/engineering/ci-plan-compiler/` | **상태**: In Review | **HTML**: [prd.html](./prd.html)
> **근거 상태**: Actions naming은 기존 반영 사항이다. affected-test compiler는 이번 구현에서 PR required 테스트 실행에 연결한다. 상세 배경/측정 계약은 [기존 CI optimization PRD](../../planning/ci-affected-test-optimization/product-prd.md)를 참고한다.

## 1. Executive Summary · 배경과 목표

### 현행 문제

Gradle 멀티모듈은 코드의 구조 경계이지, PR 변경을 필요한 테스트로 연결하는 선택 엔진이 아니다. 현행 CI selector는 변경을 넓은 check 그룹으로 분류하고 backend 변경이면 고정된 모듈·Spring 테스트 집합을 실행한다. Toolkit module plan은 PR에서 shadow로 계산되지만 현재 필수 test 실행을 바꾸지 않는다. `Java lane`이라는 표시명도 처음 보는 사람에게 검증 목적을 설명하지 못했다.

### 해결 방향

FEAT-01은 job/step 이름을 `English concept · 한국어 목적`으로 바꾸면서 stable IDs를 보존한다. FEAT-02~04는 변경 파일을 모듈 및 역방향 의존 그래프와 연결해 필요한 모듈 테스트를 생성하고, 미분류·공통 build/CI/schema 변경에서는 전체 검증으로 전환한다. compiler 결과가 PR의 필수 Backend Tests 실행 명령으로 연결된다.

### 영향 요약

| 지표 | 현재 | 목표 | 상태 |
|---|---|---|---|
| job/step 목적형 표시 | 이번 workflow diff에서 변경 | 영어+한국어 명칭 | [확인됨] |
| required affected tests | fixed full suite | catalog 기반 모듈 및 소비자 테스트 | 구현; PR CI에서 실행 증적 필요 |
| runtime 개선률 | 이번 변경에서 측정 안 함 | 동일 환경 benchmark 이후 설정 | [미지정] |
| false-negative | 승격용 비교 지표 미정 | 승격 전에 0건 요구 | 제안 기준 |

상세 근거는 [evidence/baseline-and-metrics.md](./evidence/baseline-and-metrics.md)에 둔다.

## 2. Target Users, Problem Origin & Relief

주 사용자는 PR 작성자, 리뷰어, CI 운영자다. PR 작성자는 어떤 검사가 실행되는지 추측하고 싶지 않다. 리뷰어는 변경 영향과 required 결과가 연결됐는지 확인해야 한다. 운영자는 표시명 개선 때문에 branch protection이나 run collector가 깨지는 일을 원하지 않는다.

| 페르소나 | 기존 불편 | 제공 가치 | 기능 |
|---|---|---|---|
| PR 작성자 | `Java lane` 등 구현 중심 이름을 해석해야 함 | 이름만으로 검증 목적을 이해 | FEAT-01 |
| 리뷰어 | 모듈 영향 계획과 실제 실행이 분리돼 있음 | 선택 근거와 실행 결과 추적 | FEAT-02, FEAT-03, FEAT-05 |
| CI 운영자 | 불확실한 선택 최적화가 검증 누락을 만들 수 있음 | fail-closed fallback 및 stable required identity | FEAT-04, FEAT-05 |

근본 원인과 대안은 [reasoning/decision-log.md](./reasoning/decision-log.md)에 기록한다.

## 3. End-to-End User Flow & Feature Intervention

| 단계 | 사용자 상황 | 기존 마찰 | 기능 개입 | 개선 후 |
|---|---|---|---|---|
| 1. PR 변경 제출 | 변경 경로를 올림 | 경로가 큰 그룹만 고름 | FEAT-01 Change Set | 입력 commit/diff를 고정 |
| 2. 모듈 연결 | 모듈 경계를 이해하려 함 | Git 경로와 Gradle dependency가 따로 있음 | FEAT-02 Module Mapping · Dependency Analysis | direct/transitive 영향이 설명됨 |
| 3. 계획 생성 | 필요한 테스트를 확인 | 고정 전체 suite 또는 shadow-only plan | FEAT-03 Test Plan Compilation | task와 이유를 artifact로 검토 |
| 4. 안전 실행 | 계획을 required 검증에 연결 | 누락 가능성을 사전 판단하기 어려움 | FEAT-04 Safety Fallback | 불확실하면 full suite |
| 5. 증거·판정 | merge 준비 | 선택/실행/결과 trace가 분리될 수 있음 | FEAT-05 Evidence & Required Verdict | required 결과와 증거가 연결 |

목표 파이프라인:

```text
Change Set · 변경 파일
  → Module Mapping · 모듈 연결
  → Dependency Analysis · 의존성 영향 계산
  → Test Plan Compilation · 검증 계획 생성
  → Safety Fallback · 불확실하면 전체 검증
  → Test Execution · 테스트 실행
  → Evidence Collection · 실행 증거 수집
  → Required Verdict · 필수 판정
```

현행 상태와 예외 흐름은 [experience/scenarios-and-wireframes.md](./experience/scenarios-and-wireframes.md)를 참고한다.

## 4. Goals, Non-Goals & Features

### Goals

- PR 화면에서 검증 목적을 영어와 한국어로 설명한다.
- workflow/job/needs/output 및 required `verify` identity를 유지한다.
- 장기적으로 deterministic module/task plan과 설명 가능한 fallback을 제공한다.
- PR에서는 catalog와 build graph drift가 없는 경우 영향 모듈 테스트를 required로 실행한다.
- `develop`·`master` push와 공통 build/CI/schema 변경은 전체 테스트를 실행한다.

### Non-Goals

- 이번 naming diff에서 CI runtime을 줄이거나 성능 개선을 주장하지 않는다.
- PR 외부 시스템의 branch protection 설정은 변경하지 않는다.
- branch protection, 외부 API, DB schema를 변경하지 않는다.
- `verify`라는 job identity를 새 표시명으로 바꾸지 않는다.

### 핵심 기능

- FEAT-01 Bilingual CI Labels · 영어 개념과 한국어 목적을 표시.
- FEAT-02 Module Mapping & Dependency Analysis · 변경 파일에서 직접/전이 모듈 영향 계산.
- FEAT-03 Test Plan Compilation · task, test type, 선택 사유를 계획으로 직렬화.
- FEAT-04 Safety Fallback · 불확실한 입력은 full verification으로 전환.
- FEAT-05 Evidence & Required Verdict · 계획·실행·증거·필수 판정 연결.

## 5. Use Cases & Pipeline States

| UC | 액터 | 흐름 | 결과 |
|---|---|---|---|
| UC-01 | PR 작성자 | diff → 표시된 checks → 결과 | 검사 목적과 required 결과를 확인 |
| UC-02 | CI 운영자 | PR → shadow plan artifact | 현재 required 실행을 바꾸지 않고 계획을 관찰 |
| UC-03 | Compiler | unknown/drift/empty selection → fallback | 전체 검증 계획 선택 |

- **Empty**: 변경 경로가 없거나 계획이 비어 있음. 현행 selector는 빈 입력에서 모든 check 그룹을 선택한다.
- **Loading**: module/dependency/test-plan 계산 중. 상세 단계 표시기는 제안이다.
- **Normal**: 선택 계획과 실행 결과가 일치하고 required check가 통과.
- **Error / Drift**: mapping, graph, catalog 또는 실행 결과 불일치. 목표 방어는 affected-only 금지와 full suite fallback이다.

## 6. Architecture & Sequence

### 경계

실선: `CI` workflow, broad lane selector, catalog 기반 required Gradle test plan, full-suite fallback, `verify` verdict.

```mermaid
flowchart LR
  A[Change Set] --> B[Current CI selector]
  B --> C[Fixed full Backend Tests]
  B --> E[Test Plan Compiler]
  E --> F{Safe to narrow?}
  F -- yes --> G[Affected Module Tests]
  F -- no --> H[Full Verification]
  G --> I[Evidence]
  H --> I
  I --> J[Required Verdict: verify]
```

PR Backend Tests는 catalog의 module path와 consumer→dependency edge를 읽어 역방향 소비 모듈을 포함한다. 직접 변경한 Spring API, shared build/CI/schema, 빈·미분류 입력은 전체 테스트로 fallback한다. `develop`·`master` push는 tracked file 전체가 변경 집합이므로 full suite다. Module test plan은 `verify`가 required로 판정한다.

## 7. Technical Contracts

현재 계약 및 plan JSON은 [contracts/api-and-data-contracts.md](./contracts/api-and-data-contracts.md)에 둔다. 외부 API/DB 계약은 없다. 런타임 plan은 mode, changed paths, modules, tasks, fallback reason을 포함한다. Exact SHA와 catalog digest는 아직 artifact에 포함되지 않는다.

## 8. Requirements, Acceptance & Failure Defense

| REQ | 우선순위 | 수용 기준 |
|---|---|---|
| REQ-01 | P0 | job/step 목적을 bilingual로 표시하고 내부 IDs를 유지 |
| REQ-02 | P0 | `verify` 이름 및 결과 집계 계약 보존 |
| REQ-03 | P1 | compiler가 module, task, 선택 이유를 생성해 required 실행에 전달 |
| REQ-04 | P0 | unknown, graph error, empty selection은 full verification으로 전환 |
| REQ-05 | P1 | JUnit evidence는 실행된 task 결과를 기록하며 성능 개선 수치는 별도 측정 전 주장하지 않음 |

FAIL-01 mapping 누락, FAIL-02 dependency edge 누락, FAIL-03 required identity 변경, FAIL-04 rename/deletion 미처리, FAIL-05 측정 경계 없는 성능 주장, FAIL-06 skip/cancel을 성공으로 오인하는 문제는 [quality/task-success-and-test-plan.md](./quality/task-success-and-test-plan.md)의 방어 계약을 따른다.

수용 세부와 측정 목표는 일부 [미지정 Unassigned]이며 실측 후 승인한다.

## 9. Implementation Waves, Rollout & Rollback

- WAVE-1: bilingual names와 stable identity (PR #920).
- WAVE-2: deterministic affected plan, 역방향 의존성, fail-closed fallback 및 required test execution (현재 PR).
- WAVE-3: exact SHA/catalog digest 증거, shadow/full 비교 및 selection mismatch 관측.
- WAVE-4: measured CI duration, cache와 Spring/PostgreSQL 병목 지표 개선.

WAVE-3~4는 후속 계측 범위다. 계획 오류, 공통 경로 또는 미분류 변경은 전체 suite로 전환한다. 즉시 rollback은 compiler의 non-full 선택을 full mode로 강제하는 것이다. 상세 dependency와 독립 검증은 [delivery/implementation-waves.md](./delivery/implementation-waves.md)에 둔다.

## 10. Decisions, Open Questions & Traceability

| 결정 | 상태 | 요약 |
|---|---|---|
| DEC-01 | 확인됨 | 영어 개념과 한국어 설명 병기 |
| DEC-02 | 확인됨 | workflow/job IDs 및 `verify` 보존 |
| DEC-03 | 구현 | catalog 기반 PR module selection, unknown/shared 변경은 full |
| DEC-04 | 제안 | 한 Gradle invocation 유지, 목적형 step labels |

열린 질문: OQ-01 어느 변경 유형이 module-local 테스트로 안전하게 좁혀지는가? OQ-02 승격 전 필요한 shadow 비교 표본/기간은? OQ-03 median/p95 목표와 runner/cache 측정 경계는? 모두 [미지정 Unassigned].

추적: FEAT-01..05 → UC-01..03 → REQ-01..05 → FAIL-01..06 → WAVE-1..5. 각 상세 계약은 7개 근거 폴더에 기록되어 있다.
