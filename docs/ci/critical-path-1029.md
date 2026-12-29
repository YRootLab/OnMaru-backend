# 온마루 CI에서 테스트 선택 이후에 남는 시간

기준은 develop f3078d93, 관련 이슈는 #867, #1023, #1026, #1029다. 첫 실패를 아는 시간, 최종 verify까지의 경과 시간, 소비한 러너 시간을 각각 기록한다.

## 실제 병목

[패치 PR의 실행 기록](https://github.com/YRootLab/OnMaru-backend/actions/runs/52372595759)에서 API와 shared-web 빌드 파일 및 잠금 파일 네 개는 spring-api-change-requires-full-suite를 선택했다. 수집 결과는 1,413건 중 1,408건 실행, 5건 건너뜀, 결과 캐시 0건이다. Gradle 작업 시간 합계 475.964초 중 Spring 테스트가 439.368초였다. 컨테이너 17회 72.008초, Spring 컨텍스트 26회 14.105초, Flyway 8회 2.655초는 테스트 안에서 측정돼 합산하면 중복이다.

[지도 변경 실행](https://github.com/YRootLab/OnMaru-backend/actions/runs/52378542056)은 테스트를 마친 뒤 운영용 H3 의존성 잠금 누락으로 실패했다. 이제 전체 계획에서 한 번의 Gradle 호출로 bootJar를 먼저 요청한다. 실제 dry-run에서 bootJar 다음에 기존 14개 테스트 작업이 모두 나왔다. 증분 빌드와 깨끗한 CI의 절약 시간은 다르다.

## 선택과 실행을 분리했다

1. 변경 분류와 모듈 컴파일러가 루트 메타데이터 목록을 공유한다. 모르는 런타임 파일, 공통 빌드, Spring 변경은 전체 실행을 유지한다. 변경된 모듈의 역의존 관계를 계속 순회한다.
2. 최근 첫 부모 병합 100개의 첫 부모 대비 경로를 현재 카탈로그로 재생했다. 전체 계획은 94건에서 91건으로 감소했다. 이 중 3d5a458d와 585c8371은 Java 작업이 애초에 시작되지 않는 문서 변경이다. 실제 이점은 c798c05b 한 건에서 14개가 5개로 줄어든 것이다. 작업 수는 초 단위 성능이 아니다.
3. 전체 실행은 CI 전용 속성으로 Spring 클래스 실행 JVM 수를 제한한다. Gradle 전체 worker 상한 2는 그대로다. 테스트 메서드 안의 병렬성은 변경하지 않는다. 일반 로컬, 부하 테스트와 기존 벤치마크 샤드에는 적용하지 않는다. 저장소 변수 CI_SPRING_FORKS를 1로 두면 직렬로 복귀한다. 잘못된 설정이나 빈 Java 계획은 실패한다.
4. push와 PR에서 결과를 무조건 공유하지 않는다. 실제 병합 트리, 기준 커밋, 의존성 잠금 및 실행 환경이 다를 수 있다. 같은 시각에 겹친 두 CI를 합산해 사용자 대기 시간으로 보고하지 않는다.

## 자료 비교와 결정

| 근거 | 온마루에 적용할 판단 |
|---|---|
| [Ekstazi 동적 파일 의존성](https://users.ece.utexas.edu/~gligoric/papers/GligoricETAL15Ekstazi.pdf) | 다음 단계에서는 실제 읽은 리소스까지 추적할 만하다. 첫 실행이나 기록이 없는 경우를 위해 전체 경로를 남긴다. |
| [STARTS 정적 선택](https://experts.illinois.edu/en/publications/starts-static-regression-test-selection/) | 현재의 모듈 역의존성보다 세밀한 클래스 그래프를 쓸 수 있다. 리플렉션과 SQL 의존성은 별도 검증이 필요하다. |
| [Facebook Predictive Test Selection](https://ieeexplore.ieee.org/abstract/document/8804462) | 실패 이력 기반 예측은 우선순위 후보로 둔다. 지금은 누락률을 평가할 이력이 부족하다. |
| [Google CI 회귀 테스트 연구](https://research.google/pubs/techniques-for-improving-regression-testing-in-continuous-integration-development-environments/) | 제출 전 조기 실패와 병합 후 검증의 역할을 구분한다. 운영 패키징을 앞당긴 이유다. |
| [Gradle JVM 테스트](https://docs.gradle.org/current/userguide/java_testing.html) | maxParallelForks로 클래스 단위를 병렬화한다. 프로세스별 DB와 출력 파일의 격리를 확인한다. |
| [Gradle 빌드 성능](https://docs.gradle.org/current/userguide/performance.html) | Gradle을 두 번 기동하는 비용을 줄이고 worker 상한을 유지한다. |
| [Spring 컨텍스트 캐시](https://docs.spring.io/spring/reference/7.0/testing/testcontext-framework/ctx-management/caching.html) | 정적 캐시는 JVM 사이에서 공유되지 않는다. 포크를 늘리면 중복 초기화가 늘 수 있다. |
| [Testcontainers 수명주기](https://java.testcontainers.org/test_framework_integration/junit_4/) | JVM마다 SharedPostgresFixture 템플릿이 따로 만들어진다. 새 포크가 오히려 느릴 수 있어 적은 수로 비교한다. |
| [CircleCI 시간 기반 분할](https://circleci.com/docs/guides/optimize/parallelism-faster-jobs/) | 클래스별 소요 시간 이력이 쌓이면 긴 DB 테스트와 짧은 단위 테스트를 균등 배치하는 방안이 있다. |
| [GitHub Actions 행렬과 동시성](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax) | 러너를 늘리는 방식은 이미지 다운로드와 증적 병합이 추가된다. 이번에는 한 작업의 결과 경로를 유지한다. |
| [Practical Test Pyramid](https://martinfowler.com/articles/practical-test-pyramid.html) | 컨트롤러 검증 중 순수 변환은 별도 단위 테스트 후보로 둔다. 권한·직렬화·DB 트랜잭션 검사는 유지한다. |

## 재검증

동일 SHA와 JDK, Docker 이미지, 러너 사양에서 1·2를 교차 배치해 최소 3회씩 비교한다. 각 시도에서 테스트 클래스·이름·건너뜀 목록을 대조하고 실패도 보존한다. 재시도가 필요하거나 메모리 부족, 지도 3만 건 지연 한도 초과, 미실행 증가가 있으면 직렬로 복귀한다. 실행 시간 중앙값과 범위, 최초 실패 감지 시점, 총 러너 분을 별도로 보고한다. #1026의 수집기 비용 실험과는 분리한다.

## 로컬 탐색 결과

2026-12-29에 같은 작업 폴더에서 직렬 186.912초, 두 JVM 110.998초였다. 차이는 75.914초(40.6%)다. 각 1회, 직렬을 먼저 실행했고 다른 개발 작업과 캐시 온도를 통제하지 않았다. 양쪽 모두 Gradle 작업 46개 중 테스트 작업만 다시 실행됐다. 22개 XML의 클래스명·테스트명·결과별 중복 수를 대조해 통과 104건과 건너뜀 2건이 일치했다. 3만 건 지도 부하 검사는 이 표본에 없다. GitHub Actions 전체 시간이나 이전 컴파일러 대비 개선율로 환산하지 않는다.

```bash
for n in 1 2; do
  time ./gradlew --init-script build-logic/ci-performance.gradle.kts \
    :apps:spring-api:bootJar :apps:spring-api:test --rerun \
    --tests '*JdbcStamp*' --tests '*MapCollab*' --tests '*Planner*' \
    --tests '*SwaggerEndpointTests' --tests '*DatabaseMigrationContractTests' \
    --tests '*IdentityMigrationTests' --tests '*MapInfo*Tests' \
    -Ponmaru.ci.performance.enabled=true -Ponmaru.ci.spring-forks=$n --no-daemon || exit 1
  cp -R apps/spring-api/build/test-results/test "$(mktemp -d)/results-$n"
done
```
