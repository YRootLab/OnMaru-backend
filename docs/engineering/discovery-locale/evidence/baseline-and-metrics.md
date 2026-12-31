# 비교 표본과 재현

2026-12-31. 운영 문제 관찰은 이전 세션의 명령 결과에 근거한다. 원격 응답을 받지 못한 표본이므로 비교에서 제외한다. 로컬은 BE 2c7452ee와 이 패치의 Java 21, Spring JDBC, PostgreSQL 17 Testcontainers, Hikari 최대 4연결을 썼다. 측정 단위는 두 요청의 저장소 작업을 한 스레드에서 연속 실행한 시간이다. HTTP, 회원 인증, 브라우저는 제외했다.

| 원본 | 입력 | 전 중앙값 ms | 후 중앙값 ms | 전 최대 ms | 후 최대 ms |
|---|---|---:|---:|---:|---:|
| [기본 비교](DiscoveryTimingTests.csv) | 400곳 중 40곳 자격 후보 |134.549|82.992|219.83|134.11|
| [반례](EmptyDiscoveryTimingTests.csv) | 400곳 중 0곳 |54.582|82.661|94.96|120.56|
| [캐시 미스](PublicContentLocalizerTimingTests.csv) | 80ms 처리 대역 한 건 |85.225|0.592|91.62|2.99|

CSV 열은 실험 이름, 반복 번호, 버전, 경과 나노초 순이다. 음수 번호 3회 예열은 통계에서 뺀다. 원본 저장 시점의 실행을 재현하려면 변경사항을 적용한 별도 빈 작업 트리에서 다음 명령을 실행한다. 생성기는 테스트용 Java 파일 여섯 개를 작성한다. Hikari 의존성을 포함하기 위해 해당 Gradle 환경변수를 설정한다. 기본 테스트에서는 생성물을 제외한다.

```sh
D=docs/engineering/discovery-locale
python3 "$D/evidence/localizer.py"
PLANNER_TEST_PORT=0 ./gradlew :apps:spring-api:test --tests '*DiscoveryTimingTests' --tests '*JdbcDiscoveryReadStoreTests' --tests '*DiscoveryControllerTests' --tests '*PublicContentLocal*Tests'
for f in apps/spring-api/build/test-results/test/*TimingTests.xml; do
  grep -hoE '(DISCOVERY|LOCALE),[^< ]*' "$f" > "/tmp/$(basename "$f").csv"
done
python3 "$D/evidence/summary.py" /tmp/*TimingTests.xml.csv
```

[생성기](localizer.py)에서 기준 코드를 git show로 추출한다. [데이터와 검증문](benchmark.java.txt)에서 활성 승인 400개를 생성한 뒤 공개 카탈로그 40개 또는 0개를 연결한다. 기존 코드가 80회 또는 0회 별도 호출하는지 확인하고 1·2페이지 객체 일치도 검사한다. 쿼리 플랜, 운영 데이터 분포, 동시 사용자, 캐시 적중 분포는 미측정이다. 테스트에 포함된 인증 정보는 격리된 테스트 컨테이너 전용이다.

초기 실험 first-attempt.csv, run.csv, no-eligible.csv는 DriverManager 기반 예비 실행이다. pool40.csv와 pool0.csv는 트랜잭션 설정 조회 통합 이전의 중간 판본이다. 성과 수치는 위 표의 세 파일로만 계산한다. 집계는 데이터마다 15쌍으로 분리한다.
