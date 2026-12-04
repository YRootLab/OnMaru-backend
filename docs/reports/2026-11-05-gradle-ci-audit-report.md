# Gradle 멀티모듈과 GitHub Actions CI 성능 감사 보고서

- 상태: **감사 완료 — 개선 성과 아님**. 최적화 코드는 아직 적용하지 않았다.
- 작성일: 2026-11-26 (감사 기준 commit `ecfde20904375fec1bcc35a0b8188de1c0da2ca2`)
- 관련 이슈: [#799](https://github.com/YRootLab/OnMaru-backend/issues/799), 상위 [#867](https://github.com/YRootLab/OnMaru-backend/issues/867)
- 범위: Gradle 멀티모듈 구조, `ci.yml` job 구조, Java lane 실행 시간, Gradle 설정(Build Cache·Configuration Cache·worker)
- 데이터 원칙: 원시 로그와 secret은 저장하지 않는다. 실행 링크와 집계 수치만 기록한다. 실패·취소 실행은 성능 판정에서 제외한다.

## 결론

1. **병목은 `:apps:spring-api` 전체 테스트다.** 이 모듈은 도메인·어댑터를 모두 조립하므로, 변경이 작아도 Spring Context와 Testcontainers 기반 PostgreSQL 테스트 전체가 실행된다. 최근 `develop` 실행에서 Java lane이 전체 `verify` 시간을 거의 결정했다.
2. **현재 Build Cache는 꺼져 있다.** `gradle.properties`의 `onmaru.ci.performance.build-cache=false`가 원인이다. dependency cache는 복원되지만 task 출력(`FROM-CACHE`)은 재사용되지 않는다.
3. **같은 commit에서도 Java lane 시간이 거의 두 배 차이 났다.** 2026-11-25 기준선 3회는 18분 13초, 18분 44초, 9분 56초였다. 원인은 기록되지 않은 cache 상태 차이로 추정된다. 단축 효과를 판정하려면 cache 상태를 함께 기록해야 한다.
4. **Gradle 9.7.1 wrapper와 Configuration Cache 경로는 아직 검증되지 않았다.** collector 구현(#867 P1) 전에는 이 부분을 실측할 수 없다.

## 1. Gradle 멀티모듈 구조

`settings.gradle.kts`에 포함된 Gradle 프로젝트는 14개다. 이슈 본문의 "13개 모듈"은 `build-logic`을 제외한 과거 수치로 보이며, 이 보고서는 현재 파일 기준을 사용한다.

| 구분 | 프로젝트 | 비고 |
|---|---|---|
| 애플리케이션 | `apps:spring-api` | 모든 모듈을 조립하는 최상위 실행 모듈. 전체 Spring 테스트 소유 |
| 어댑터 | `adapters:tourism-api`, `adapters:persistence-jdbc` | 외부 API 연동, JDBC 영속성 |
| 도메인 모듈 | `modules:catalog`, `kcontents`, `audio`, `community`, `identity`, `insights`, `journey`, `operations`, `stamp`, `map-collab` | 기능별 비즈니스 규칙 |
| 공용 | `modules:shared-web` | 웹 공통 설정, 여러 모듈이 의존 |

의존 방향의 핵심은 다음과 같다.

```mermaid
flowchart LR
    SHARED[modules:shared-web] --> DOMAIN[도메인 모듈들]
    DOMAIN --> PERSIST[adapters:persistence-jdbc]
    DOMAIN --> TOUR[adapters:tourism-api]
    DOMAIN --> APP[apps:spring-api]
    PERSIST --> APP
    TOUR --> APP
```

*`apps:spring-api`가 모든 모듈을 소비하므로, 하위 모듈 변경은 역방향 의존을 따라 항상 이 모듈의 테스트까지 번진다. 정확한 간선은 Gradle project dependency graph에서 추출해야 하며, 이 그림은 개념도다.*

Affected test 선택에서 이 구조가 주는 제약은 명확하다. 공용 모듈이나 `apps:spring-api` 쪽 변경은 선택 실행으로 줄일 수 없고, 전체 검증으로 되돌리는 fail-closed fallback이 필요하다.

## 2. `ci.yml` job 구조

`plan`이 변경 범위를 계산한 뒤 네 개 lane을 병렬로 시작하고, `verify`가 모두의 결과를 종합한다.

```mermaid
flowchart TD
    PLAN[plan] --> HYG[hygiene]
    PLAN --> JAVA[Java 모듈 및 Spring API 전체 테스트]
    PLAN --> CON[contract]
    PLAN --> AI[ai]
    HYG --> VERIFY[verify]
    JAVA --> VERIFY
    CON --> VERIFY
    AI --> VERIFY
```

*`ci.yml`의 `needs` 선언(plan → hygiene·java·contract·ai → verify)을 그대로 옮긴 것이다.*

`verify`는 required check이므로 종종 가장 늦게 끝나는 lane의 시간을 그대로 물려받는다. 현재 구조에서 Java lane이 그 lane이다.

## 3. 실측 기준선 (2026-11-25)

commit `ecfde209`에서 `workflow_dispatch`로 3회 실행했다. Java lane은 모든 Gradle 테스트를 실행한다.

| Run | 전체 `verify` 완료 | Java lane 시작 → 종료 | Java lane 소요 | 결과 |
|---|---|---|---:|---|
| [45524190243](https://github.com/YRootLab/OnMaru-backend/actions/runs/45524190243) | 01:32:32Z | 01:14:10 → 01:32:23 | 18분 13초 | success |
| [45526535952](https://github.com/YRootLab/OnMaru-backend/actions/runs/45526535952) | 01:51:52Z | 01:33:01 → 01:51:45 | 18분 44초 | success |
| [45528851563](https://github.com/YRootLab/OnMaru-backend/actions/runs/45528851563) | 02:02:16Z | 01:52:12 → 02:02:08 | 9분 56초 | success |

관찰된 사실은 다음과 같다.

- 세 실행 모두 같은 commit이고, 실패나 취소가 없다.
- 세 번째 실행은 Java lane이 약 절반이다. cache 상태는 워크플로에 기록되지 않아 확인할 수 없다.
- 다른 lane(`plan`, `hygiene`, `contract`, `ai`)은 모두 1분 이내에 끝났다.
- 전체 `verify`는 Java lane 종료 후 약 5초 안에 끝난다.

이 세 값을 "최적화 효과"로 읽으면 안 된다. 같은 조건의 반복 표본이 더 필요하고, p95 판단에는 표본이 부족하다(PRD 기준 운영 p95는 14일 100건 이상).

## 4. 과거 측정과의 관계

이전 보고서는 다음과 같이 기록되어 있다. 조건이 달라서 직접 합산하지 않는다.

- [2026-09-24 직렬 기준선](2026-09-24-ci-parallelization-baseline.md): PR CI 약 6분 40초~7분 34초, Spring API 테스트가 약 절반.
- [2026-09-27 예측 보고서](2026-09-27-java-ci-performance-forecast.md): 단일 도메인 PR은 45~65% 단축 가능성이 있다고 예측. 실측 성과가 아니다.
- [2026-10-05 Gradle profile 3+3 실측](2026-10-05-ci-performance-measurement.md): workers 4→2, build cache 비활성 조건에서 중앙값 711초→545초(약 23%). 표본 3회, cache 상태는 cold로 고정된 실험이다.

2026-10-05 결과는 "workers 조정이 Java 시간을 줄일 수 있다"는 신호이지만, Build Cache 활성화 효과나 affected 선택 효과는 아직 측정되지 않았다.

## 5. 감사 scorecard

| 영역 | 상태 | 근거 |
|---|---|---|
| 모듈 경계 | 양호 | 14개 프로젝트가 분리되어 있으나 `apps:spring-api`가 모든 모듈을 소비 |
| 변경 영향 선택 | 미구현 | Git diff → 모듈 매핑이나 reverse dependency 선택기가 없다 |
| Gradle Build Cache | 비활성 | `gradle.properties`에서 `false` |
| Configuration Cache | 미검증 | Gradle 9.7.1 wrapper는 있으나 collector 호환성 실측이 없다 |
| 테스트 구조 | 병목 | Web Boundary 테스트 다수가 `@SpringBootTest + @AutoConfigureMockMvc` |
| 계측 | 부분 | 기존 `collect-ci-baseline`은 completed run에서 job 시간만 수집. 계층별 collector 없음 |
| 표본 신뢰도 | 부족 | 동일 commit 3회뿐. cache 상태 미기록. p95 산출 불가 |

## 6. 개선 로드맵

이슈 본문의 P0~P2를 따른다. 각 항목의 완료 기준은 [#867 본문](https://github.com/YRootLab/OnMaru-backend/issues/867)과 PRD(`docs/planning/ci-affected-test-optimization/product-prd.md`)를 정본으로 한다.

| 단계 | 내용 | 현재 상태 |
|---|---|---|
| P0 | 기준선 3~5회 고정 | 3회 완료(2026-11-25). 수집·정규화(`collect-ci-baseline.yml`)는 미실행 |
| P1 | 계층별 collector, `ci-performance-evidence.json` 업로드 | 미착수. 기존 `ci-run-collector.mjs`는 job 단위만 수집 |
| P2 | affected test planner, Remote Build Cache | 미착수. Build Cache는 `false` |
| P3 | 비교 엔진으로 단축 효과 실측 | 미착수 |

목표 지표는 단일 모듈 feature PR의 required CI 중앙값 40% 이상 단축, warm task cache hit 60% 이상이다. 이는 아직 달성하지 않았다.

## 7. 한계

- 14개 프로젝트 구조는 현재 파일 기준이며, 실제 의존 간선은 Gradle이 추출하지 않았다.
- 2026-11-25 세 표본은 cache 상태를 기록하지 않았다.
- 이 보고서는 #799 본문이 요구한 "15회 실측 baseline"을 충족하지 않는다. 수치는 위 3회와 기존 보고서 값만 사용한다.
- Toolkit `7ecbb89`와 `27dae3a` 고정 차이는 기준선 실행에 영향을 주지 않으나, 비교 엔진 버전으로는 통일해야 한다.

## 재현 방법

```bash
gh run view <run-id> --json jobs --jq '.jobs[] | "\(.name) | \(.conclusion) | \(.startedAt) -> \(.completedAt)"'
gh workflow run ci.yml --ref develop
```

설정 확인:

```bash
grep -n "build-cache" gradle.properties
grep -n "include(" settings.gradle.kts
```
