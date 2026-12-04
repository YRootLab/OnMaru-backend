# CI Plan Compiler: 변경에서 필수 판정까지

> 상태: 목표 설계. 아래 구현 상태는 2026-12-02의 workflow와 저장소 코드를 기준으로 한다.
> 관련 Issue: [#867](https://github.com/YRootLab/OnMaru-backend/issues/867)
> PRD 패키지와 인터랙티브 HTML: [CI Plan Compiler](../../engineering/ci-plan-compiler/README.md)

CI Plan Compiler는 변경된 파일과 저장소의 모듈·테스트 계약을 읽어 실행 계획을 만드는 개념이다. 현재 단일 compiler 프로그램이 완성됐다는 뜻은 아니다. 지금은 넓은 job 그룹 선택과 shadow module plan이 따로 존재하며, affected test는 required 실행에 연결되지 않았다.

## 파이프라인

```mermaid
flowchart TD
    A[Change Set · 변경 파일] --> B[Module Mapping · 파일을 모듈에 연결]
    B --> C[Dependency Analysis · 의존 모듈 영향 계산]
    C --> D[Test Plan Compilation · 필요한 검증 계획 생성]
    D --> E{Safety Fallback · 안전하게 좁힐 수 있는가?}
    E -- yes --> F[Test Execution · 선택 테스트 실행]
    E -- no --> G[Full Verification · 전체 검증 실행]
    F --> H[Evidence Collection · 실행 증거 수집]
    G --> H
    H --> I[Required Verdict · 필수 검사 결과 판정]
```

## 단계별 계약과 현행 상태

| 단계 | 입력 | 산출물 | 현재 상태 |
|---|---|---|---|
| Change Set · 변경 파일 | base/head commit | 변경·삭제·rename 경로 목록 | 구현됨: `select-ci-checks.mjs`가 PR diff를 읽고 큰 check 그룹을 선택 |
| Module Mapping · 모듈 연결 | 변경 경로 + `.github/benchmark-modules.yml` | 직접 변경 모듈 목록 | Shadow: Toolkit module plan이 산출하지만 required tests에 연결되지 않음 |
| Dependency Analysis · 의존성 분석 | 직접 변경 모듈 + Gradle/catalog edges | 영향 모듈과 전파 경로 | 부분 구현: catalog/drift 검사는 있음. required planner가 역방향 의존성을 적용하지 않음 |
| Test Plan Compilation · 테스트 계획 생성 | 영향 모듈 + test catalog + 변경 유형 | task 목록, test type, 선택 근거 | 계획: required workflow는 고정 Gradle task 집합 실행 |
| Safety Fallback · 안전 전환 | 계획 + 위험 규칙 | 선택 계획 또는 전체 검증 계획 | 부분 구현: 공통 경로는 큰 check 그룹 전체를 선택. 세밀한 planner fallback은 계획 |
| Test Execution · 테스트 실행 | 선택 또는 전체 계획 | Gradle/JUnit 결과 | 구현됨: 현재 backend 변경은 전체 모듈/Spring test 수행 |
| Evidence Collection · 증거 수집 | JUnit·Actions 결과와 환경 | artifact/summary | 부분 구현: JUnit evidence 일부 저장. 모든 계층 timing과 선택 이유는 미수집 |
| Required Verdict · 필수 판정 | job 활성 상태와 결과 | 보호 규칙에 전달되는 최종 pass/fail | 구현됨: `verify`가 결과를 모음. `verify` job identity는 보호 규칙과 collector 호환성 때문에 보존 |

`Safety Fallback`이 필요한 조건에는 변경 목록 누락, root Gradle/build logic 변경, shared fixture, schema/Flyway 변경, selector/catalog 변경, graph 추출 실패, 미분류 파일, 0개 선택 결과가 포함된다. 이런 경우 affected 성공으로 간주하지 않고 full plan을 선택해야 한다.

## Actions 이름 사전

| 내부 job ID | 화면 표시 이름 | 판단 근거 |
|---|---|---|
| `plan` | `Change Analysis · 변경 파일별 검증 작업 선택` | 현재 실제 수행은 broad check-group selection |
| `hygiene` | `Repository Checks · 저장소 규칙 검사` | 문서·구조·Node 자동화 검사 |
| `java` | `Backend Tests · 백엔드 전체 회귀 테스트` | 현재 affected tests를 required로 실행하지 않음 |
| `contract` | `API & Data Contracts · API·데이터 계약 검증` | API/데이터 계약과 생성 산출물 검사 |
| `ai` | `AI Quality Checks · AI 테스트 및 품질 평가` | FastAPI tests, evals, lint, typecheck |
| `affected-plan-shadow` | `Affected Test Plan (Shadow) · 영향 모듈 계획 확인 (관찰 전용)` | 계획만 산출하며 테스트 미실행 |
| `verify` | job 이름 `verify` 유지; step은 `Required Verdict · 필수 검사 결과 판정` | required check와 기준선 collector가 `verify`를 식별자로 사용 |

Workflow의 최상위 이름 `CI`와 내부 job ID는 stable identity다. 화면 이름을 바꾸어도 `needs`, output names, collector 매핑을 바꾸지 않는다. `verify` job에 display `name`을 설정하면 collector가 `job.name === 'verify'`로 집계 job을 찾지 못할 수 있으므로, step 이름만 바꾸고 job은 그대로 둔다. telemetry에는 raw display string 대신 bounded logical ID를 사용한다.

## 모듈 테스트와 통합 테스트를 나누는 기준

`Test Plan`은 언어 이름이 아닌 검증 목적을 사용한다.

| test type | 화면 용어 | 의미 |
|---|---|---|
| `unit` | `Unit Tests · 단위 테스트` | 작은 module 규칙을 외부 서비스 없이 검사 |
| `application-integration` | `Application Integration Tests · 애플리케이션 통합 테스트` | Spring wiring, HTTP/security와 여러 구성요소 협력 검사 |
| `postgres-integration` | `PostgreSQL Integration Tests · PostgreSQL 통합 테스트` | 실제 PostgreSQL transaction, constraint, persistence 검사 |
| `migration` | `Migration Verification · 마이그레이션 검증` | 빈 DB 및 기존 schema upgrade 검사 |
| `packaging` | `Application Packaging · 실행 artifact 생성` | 배포 가능한 Spring Boot JAR 생성 |

별도 GitHub job은 runner startup, checkout, Gradle configuration과 cache setup을 반복할 수 있다. 우선 한 Gradle invocation을 유지하고 화면에는 명확한 step과 Job Summary를 제공한다. 실제 process 분리는 같은 commit·runner·cache 조건에서 시간이 이득일 때만 별도 변경으로 채택한다.

## 구현 순서

1. Bilingual job/step labels와 stable IDs를 반영한다. 기존 required context `verify`와 workflow identity는 보존한다.
2. Module Mapping과 Dependency Analysis 결과를 이유가 포함된 `test-plan.json` artifact로 shadow 출력한다.
3. full/affected 계획을 동일 commit에서 비교한다. 누락 테스트가 한 번이라도 있으면 해당 변경 유형을 full fallback한다.
4. 삭제·rename, shared/build/schema 변경, 0개 선택, graph 오류, PR merge base 변경을 contract test로 고정한다.
5. `selected`, `executed_now`, `verified_from_cache`를 분리한 evidence를 저장하고 sample 수와 실패·취소를 함께 비교한다.
6. false-negative 조건과 피드백 시간 기준을 충족한 변경 유형만 affected tests를 PR required check로 승격한다. develop/release는 exact-SHA full regression을 유지한다.

이 PR의 구현 범위는 첫 단계의 표시명과 기존 계약 테스트 이름 갱신이다. 2~6단계는 별도 구현 Wave이며, 현재 성능 보고서의 919s→490s fixture 개선과 섞어 성과로 계산하지 않는다.
