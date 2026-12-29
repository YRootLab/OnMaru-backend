# 온마루 백엔드 CI에서 가장 오래 걸린 검증은 무엇이었나

2026.12.29  ·  [이슈 #1031](https://github.com/YRootLab/OnMaru-backend/issues/1031)  ·  [변경 코드 #1032](https://github.com/YRootLab/OnMaru-backend/pull/1032)  ·  최종 측정 커밋 `8bbb4647`

**직전 9분 53초 → 최종 4분 34초.** 전체 PR 대기 시간을 319초(53.8%) 줄였다. 마지막 실행의 5분 대비 여유는 26초다. 각 단계는 별도 PR 실행 관측치다. 고정 성능 보장이나 p95가 아니다.


|전체 계획|CI 경과|최장 Java(초)|러너 합계|JUnit|건너뜀|
|---|---|---|---|---|---|
|[단일 JVM](https://github.com/YRootLab/OnMaru-backend/actions/runs/52384722521)|10분 33초|579|13분 31초|1417|5|
|[JVM 2개](https://github.com/YRootLab/OnMaru-backend/actions/runs/52429907277)|9분 53초|560|13분 33초|1417|5|
|[분할 1차](https://github.com/YRootLab/OnMaru-backend/actions/runs/52434489697)|4분 58초|262|20분 44초|1417|5|
|[분할 + DB 복제](https://github.com/YRootLab/OnMaru-backend/actions/runs/52435194325)|4분 34초|235|20분 10초|1417|5|


CI 경과는 GitHub created_at부터 updated_at까지로, 시작 대기와 필수 verify를 포함한다. 러너 합계는 모든 작업의 started_at부터 completed_at까지 더한 값이다. 청구서와 다르다. 최종 합계는 직전보다 +48.8% 변했다. 병렬화로 개발자의 대기 시간과 인프라 점유 시간이 반대로 움직였다.

[297개 클래스별 두 실행 원자료](ci-1031-suites.csv)

## 01  왜 두 배로 병렬화해도 40초만 줄었나

직전 593초는 **시작·계획·배정 19초 + Java 작업 560초 + 최종 판정까지 14초**로 나뉜다. DB 문서 166초, AI 20초, 계약 26초, 저장소 검사 29초는 Java와 겹쳤다. 이들을 줄여도 해당 실행의 종료 시각은 거의 변하지 않는다.

Java 작업에서 Spring test가 380.958초(68.0%)였다. 나머지 179.042초에는 체크아웃, Gradle 다운로드와 설정, 의존성 해석, 모듈 테스트, 패키징, 증거 업로드 등이 섞여 있다. 실제 로그에서 Gradle 캐시 미적중 후 02:02:58 UTC 다운로드가 시작됐고 02:05:36에 compileTestJava 로그가 나왔다. 두 로그 간격을 컴파일 순수 시간으로 해석하지 않았다.

단일 JVM → 두 JVM에서 Spring 작업은 406.989 → 380.958초였다. 계측된 컨테이너 시작은 17 → 19건, 시간 합은 60.435 → 105.603초였다. JVM별 템플릿과 컨텍스트가 공유되지 않고 CPU·디스크가 경합할 수 있다. 서로 다른 러너에서 측정했으므로 이 변화만으로 인과관계를 확정할 수 없다.

## 02  Java 테스트를 전부 통합 테스트로 돌리고 있었나

분할 1차의 JUnit XML 297개를 변경 전 테스트 소스와 연결했다. 아래 순서대로 처음 일치하는 분류에 한 번만 배정했다. 시간은 클래스별 보고 시간의 합으로 병렬 구간이 중복된다.


|분류 기준|클래스|건수|건너뜀|합계(초)|
|---|---|---|---|---|
|모듈·어댑터|97|503|0|3.31|
|@SpringBootTest 직접 선언|46|272|1|84.02|
|Flyway.configure 직접 호출|15|69|2|227.14|
|SharedPostgresFixture 참조|40|239|0|202.98|
|기타 컨테이너·공유 트랜잭션 표식|5|9|0|38.6|
|나머지 Spring 앱 테스트|94|325|2|45.09|


- 모듈·어댑터가 전체의 35.5%지만 시간 합의 0.6%다. 이 테스트를 생략해 얻는 이점은 작다. 나머지 94개에는 ArchUnit도 있어 모두 순수 단위 테스트로 분류할 수 없다.
- Boot 46개 클래스가 매번 서버를 띄우는 것은 아니다. 분할 1차 컨텍스트 계측은 28회였다. MockMvc에서 인증 필터·CORS·예외 매핑을 통과시키는 계약은 실제 설정 조합을 검증하므로 유지했다.
- Flyway 직접 호출과 템플릿 참조 두 그룹은 합계 430.12초로 601.138초의 약 72%다. 여기에는 SQL·테스트 본문도 들어간다. Flyway 계측이 잡는 일부 호출만 보고 DB 비용을 추정하면 과소평가한다.
- 지도 카탈로그는 3만 건을 넣고 목록과 줌 프로필별로 각 20회 측정한다. 목록 p95 200ms, 뷰포트 p95 500ms 상한을 유지했다. 27개 메서드를 합친 클래스 시간과 개별 요청 지연은 별개의 지표다.

## 03  실행 구조를 어떻게 바꿨나

1. 변경 경로 분석과 기존 영향 모듈 컴파일러가 full-suite를 선택할 때만 러너 다섯 대를 요청한다. affected는 한 대에서 원래 선택한 작업만 실행한다. PR에서 지정한 모듈을 추가로 빼지 않는다.
2. core가 bootJar와 비 Spring 모듈을 한 번 책임진다. Spring 앱의 컴파일된 클래스 경로는 Gradle의 단일 when 분기로 소유자를 정한다. 중첩 클래스는 바깥 클래스와 함께 가고 미분류 경로는 core에 남는다.
3. 각 러너는 최대 두 테스트 JVM을 쓴다. Gradle 실행 JVM에만 `-XX:TieredStopAtLevel=1`과 1GB 힙을 적용했다. PostGIS 이미지를 컴파일과 겹쳐 받도록 시도한다. 선행 다운로드에 실패하면 실제 Testcontainers 실행이 다시 이미지를 요구한다.
4. 각 작업이 클래스별 시간·성공/실패 수·계층 이벤트를 기록한다. 원본 JUnit 로그와 요청 본문은 이 산출물에 포함하지 않는다. verify가 같은 실행의 최신 작업별 결과를 병합한다. 작업 누락·중복 클래스·빈 분할·실패 작업을 성공으로 처리하지 않는다.


|러너|최종 클래스|최종 건수|1차 Spring(초)|최종 Spring(초)|최종 최장 클래스|
|---|---|---|---|---|---|
|core|161|726|43.9|45.15|ModuleBoundaryArchUnitTests|
|jdbc|40|192|115.49|64.33|JdbcJourneyDiagnosticStoreTests|
|schema|11|64|97.45|69.02|JdbcTourApiCatalogPublisherTests|
|upgrade|7|47|59.99|92.36|DatabaseMigrationContractTests|
|web|78|388|53.98|45.95|ExplorationCreateFacadeJdbcAcceptanceTests|


1차 JDBC 115.486초 중 JdbcTourApiCatalogPublisherTests 한 클래스가 51.682초였다. 다른 JVM도 동시에 실행되므로 이 둘을 단순 차감할 수 없다. 지도 클래스는 schema로, StagingFixtureTests와 AiPostgresRuntimeIntegrationTests는 upgrade로 이동했다. 실행별 비교에서 각 러너의 구성이 달라진 점에 유의한다.

분할로 생긴 중복 비용도 보인다. 직전 → 최종 Gradle 이벤트는 115 → 359건, 컨텍스트는 26 → 28회, 계측된 컨테이너는 19 → 18회였다. 컨테이너 시간 합은 105.603 → 121.407초로 늘었다. Flyway 계측은 9 → 15회로 늘었는데, 기존 직접 실행을 모두 계측하지 않았고 새 JVM마다 템플릿 생성이 기록되기 때문이다. 사전 다운로드가 이미지 준비 시간을 줄였다는 독립적인 증거는 없다.

실제 분할 결과로 로컬 병합기를 재검증했다. 297개 집계, 재실행 시 최신 결과 선택, 중복 클래스 거부, 누락 작업 거부 네 시나리오를 통과했다.

## 04  실제 DB 동작을 유지한 11개 클래스

기존에는 최신 상태에서 제약과 데이터만 확인할 때도 스키마를 지우고 PostGIS 및 전체 Flyway 이력을 반복했다. 이제 JVM별로 준비한 최신 템플릿에서 매 테스트마다 고유 이름의 DB를 생성한다. 데이터는 서로 공유하지 않는다. 직접 호출 43곳과 ResearchJob의 BeforeEach 6회를 합쳐 49회가 복제 경로로 바뀌었다. 템플릿 생성 자체에도 비용이 들므로 49회 전부가 순절감은 아니다.


|테스트 클래스|건수|분할 1차(초)|최종(초)|증감(초)|
|---|---|---|---|---|
|AudioMigrationTests|6|31.641|14.881|-16.76|
|CommunityMigrationTests|4|23.882|13.523|-10.359|
|CatalogMigrationTests|8|22.679|28.161|5.482|
|IdentityMigrationTests|7|18.978|18.757|-0.221|
|JdbcStampMigrationTests|4|16.458|1.12|-15.338|
|JdbcResearchJobStoreTests|6|15.391|9.702|-5.689|
|RetentionCleanupJdbcTests|3|14.126|1.861|-12.265|
|OperationsMigrationTests|4|13.518|1.541|-11.977|
|InsightsMigrationTests|3|13.507|1.162|-12.345|
|JourneyMigrationTests|5|11.393|7.973|-3.42|
|RetentionCleanupMigrationTests|3|11.06|1.014|-10.046|


같은 11개 클래스의 시간 합은 **192.63초 → 99.69초**다. 첫 호출에 템플릿을 만드는 클래스가 달라지고 러너 속도도 달라진다. 관측된 차이 전체를 복제 효과로 귀속하지 않는다.

구 버전의 데이터를 넣고 다음 버전으로 올리는 검증은 전용 컨테이너에 남겼다. 특히 PostgresTestDatabase.reset은 클러스터 전역 ROLE까지 삭제한다. 공유 템플릿이 있는 서버에서 reset을 실행하면 다른 DB에 영향을 줄 수 있다. 빈 DB에서 최신까지의 이력, 동시 요청 경쟁, 데이터 보전, 마이그레이션 문서 드리프트 검사는 계속 실행한다.

## 05  최종 실행의 대기와 비용


|최종 작업|시작(초)|실행(초)|종료(초)|결과|
|---|---|---|---|---|
|Change Analysis|7|7|14|success|
|API & Data Contracts|21|34|55|success|
|Backend Tests / schema|22|190|212|success|
|Repository Checks|20|32|52|success|
|Backend Tests / upgrade|21|235|256|success|
|AI Quality Checks|21|19|40|success|
|Backend Tests / web|20|169|189|success|
|Backend Tests / jdbc|32|182|214|success|
|Database Migration & Docs|21|159|180|success|
|Backend Tests / core|20|172|192|success|
|verify|262|11|273|success|


각 행의 시작과 종료는 workflow 생성 시점부터 잰 값이다. 가장 늦은 선행 작업 뒤에 verify가 이어진다. 러너 사이에서 컴파일 결과를 공유하지 않으므로 중복 컴파일 비용이 생긴다. 전체 러너 사용량을 더 줄이려면 동일한 커밋에서 빌드 산출물 전송 비용까지 포함해 비교해야 한다.

### 다음 병목 후보 8개


|테스트 클래스|건수|분할 1차(초)|최종(초)|증감(초)|
|---|---|---|---|---|
|JdbcTourApiCatalogPublisherTests|27|51.682|47.332|-4.35|
|DatabaseMigrationContractTests|10|17.765|35.35|17.585|
|CatalogMigrationTests|8|22.679|28.161|5.482|
|FlywayMigrationBaselineTests|4|16.739|25.704|8.965|
|ModuleBoundaryArchUnitTests|7|24.208|23.634|-0.574|
|IdentityMigrationTests|7|18.978|18.757|-0.221|
|AiPostgresRuntimeIntegrationTests|1|10.529|16.978|6.449|
|AudioMigrationTests|6|31.641|14.881|-16.76|


## 06  검증 범위와 재현 조건

- 로컬에서 `./gradlew :apps:spring-api:test --test-dry-run`과 `-Ponmaru.ci.lane=core|web|jdbc|schema|upgrade`를 한 값씩 지정한 다섯 결과의 (클래스명, 테스트명) 중복 횟수를 비교했다. 분할 전 200개 클래스 847항목과 분할 후 합집합이 일치했다. dry run은 런타임 매개변수를 모두 펼치지 않는다.
- 실제 GitHub 1차와 최종 결과의 모듈 경로 포함 XML 파일명, 클래스별 건수와 건너뜀 수를 대조했다. 297개 모두 같고 Spring 앱 914건과 기타 503건을 합쳐 1,417건이다. 1,412건 실행, 5건 조건부 제외. 과거 단일 작업의 클래스별 명단은 남아 있지 않아 과거와는 총량만 비교했다.
- 제외 5건은 cursor.bench, PLANNER_TEST_PORT, ODII 및 TourAPI 라이브 동기화, DB 문서 출력 환경변수 조건이다. DB 문서 테스트는 이번 별도 Database Migration & Docs 작업에서 수행했다. 외부 동기화나 부하 실험이 이 CI에서 검증됐다고 주장하지 않는다.
- 로컬 Node 전체 실행 중 100ms 타임아웃을 가정하는 Toolkit 자식 프로세스 테스트가 한 차례 실패했다. 동시도 2로 재검증해 282건 성공, 1건 조건부 제외였다. GitHub 검사 조건은 변경하지 않았다.
- 로컬 Apple Silicon에서 변경 전 전체 Spring 직렬 실행은 15분 34초에 914건 중 1건 실패했다. 뷰포트 p95가 613.96ms로 500ms를 넘었다. 변경 후 schema 64건에서도 같은 테스트의 목록 p95가 289.09ms로 200ms를 넘었다. 두 실행은 서로 겹쳤고 실패한 메서드만 단독으로 재실행해 1분 16초에 통과했다. 다른 Gradle 검증과 동시에 실행한 로컬 결과를 Linux 러너의 비교 기준으로 섞지 않았다. 제한값은 그대로다.

### 측정 재현

실행 링크의 ID를 RUN으로 지정해 `gh api repos/YRootLab/OnMaru-backend/actions/runs/$RUN/jobs`와 `gh run download "$RUN" -D "/tmp/ci-$RUN"`을 실행한다. junit-lane 폴더의 summary.json에서 suites를 모듈 경로가 포함된 키로 병합하고 tests와 skipped를 대조한다. 각 tasks 배열에서 :apps:spring-api:test의 duration_ms를 읽는다. 작업을 병렬화한 뒤에는 Gradle 합계보다 가장 늦은 작업의 completed_at을 먼저 본다.

### 운영 기준

향후 전체 계획 PR 20건 이상에서 캐시 적중·미적중, 큐 대기, 러너 실행, 최종 판정, 합산 러너 초를 분리한다. 실패·취소는 성공 지연 표본과 구분해 건수도 함께 공개한다. p95가 300초를 넘으면 최장 작업의 컴파일과 테스트 시간을 분리하고 클래스 배치를 재조정한다. 비용 급증 또는 분할 문제 시 저장소 변수 CI_SINGLE_RUNNER=true로 기존 단일 작업으로 돌아가고 CI_SPRING_FORKS=1로 직렬화할 수 있다. DB 픽스처는 별도 커밋을 검토해 되돌린다.

근거는 상단 실행 링크의 jobs 및 ci-layer-evidence, junit-lane 산출물이다. 분할 결과의 보관 설정은 14일이다. 직전 설계 및 선행 자료는 [기존 분석](https://github.com/YRootLab/OnMaru-backend/blob/a056d709/docs/ci/critical-path-1029.md)에 있다.
