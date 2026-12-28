# 여행 플래너 격리 부하 시험

Docker Desktop을 실행한 뒤 저장소 루트에서 아래 명령을 실행한다. Python 환경에는 psycopg, jsonschema가 필요하다. grid1008.db는 검증한 전국 SQLite 릴리스다. 파일을 생략하면 공간 검색 단계와 그 응답 검증이 빠진다.

```sh
D=docs/planning/map-collab/planner-draft
mkdir -p out/planner-lab
PLANNER_LAB_PASSWORD=$(openssl rand -hex 24) docker compose -f "$D/monitor/compose.yaml" up -d
(
  set -e
  responses=$(mktemp -d)
  trap 'rm -rf "$responses"' EXIT
  PLANNER_TEST_RESPONSES="$responses" PLANNER_SOAK_SECONDS=60 \
    out/prdtools/.venv/bin/python "$D/docker_load.py" out/semas/grid1008.db
  python3 "$D/check_responses.py" "$responses"
)
grep -E 'REMOTE CURSOR|HTTP mixed|CONTENTION|UNIQUE writes|REDIS outbox|SOAK|NATIONAL' apps/spring-api/build/test-results/test/*PlannerHttp*xml
```

[Grafana 열기](http://127.0.0.1:13008/d/onmaru-planner) · Prometheus가 1초마다 마지막 CSV 표본을 읽는다. CSV는 out/planner-lab/samples.csv에 약 50ms 간격으로 기록된다. 표본이 멈추면 마지막 값이 유지되므로 마지막 표본 이후 시간도 확인한다. 1초보다 짧은 잠금은 CSV 기준으로 본다. 저장된 카운터가 감소하면 새 시험이 시작된 것이다. 격리한 DB와 Redis는 종료 시 제거한다. 대시보드는 별도로 내린다.

```sh
PLANNER_LAB_PASSWORD=stop docker compose -f "$D/monitor/compose.yaml" down
```

- 실행 중에는 시험용 Redis만 3.6초 정지한다. 별도의 임의 포트로 구동한 인스턴스 ID를 사용한다.
- 응답 검증용 임시 디렉터리에는 테스트용 초대 토큰 등이 들어간다. 공유하거나 저장소에 추가하지 않는다.
- 성공 응답은 메서드·경로·상태마다 한 건만 검증한다. 부하에서 발생한 모든 응답의 필드, 지원되지 않는 format, 오류 DTO, WS 메시지 전체를 검사하는 도구는 아니다.
- 60초 부하는 한 명이 저장하고 동행이 다시 읽는 순차 부하다. 독립적인 12스레드 경합 시험과 구분한다. 브라우저 렌더링은 포함하지 않는다.

## #1008 전국 검색과 20인 전파 실험

위 실행의 Python 명령에 PLANNER_SEARCH_RUNS=20 PLANNER_VERIFY_SEARCH=1 PLANNER_SOAK_SECONDS=120 을 지정한다. 새 격리 DB에 V078까지 적용하고 전체 카탈로그를 적재한다. verify_search.py가 8개 검색어의 원본 및 후보 필터 적용 결과에서 정렬된 전체 공개 ID를 비교한다. EXPLAIN ANALYZE는 각 쿼리 1회, 최상위 공유 버퍼 수는 hit + read다. 순서 효과가 있어 HTTP 백분위와 구분한다.

Gradle 테스트 XML의 SEARCH는 각 키워드 1회 예열 후 반복한 HTTP 시간이다. FANOUT은 회원 20명을 두 컨텍스트에 10명씩 연결한 후 한 명이 30회 순차 편집하고 각 revision이 모든 수신함에 도착할 때까지 측정한다. 한 회원이 20개 연결을 연 시험이 아니다. SOAK은 별도 2인 단계다. 합성 세션만 3시간 유효하며 2시간 시험은 7200초로 설정한다. 운영 로그인 수명과 독립이다.

검증용 JSON, XML과 로그 원본은 외부 배포하지 않는다. 요약만 공유한다. PLANNER_VERIFY_SEARCH를 생략하면 대조와 20인 단계가 모두 생략된다.

MULTI 단계는 별도 100개 합성 회원을 10개 방에 나눠 동시에 각 방에서 10건의 수정을 수행한다. 각 방에서 10개 소켓의 planId와 revision을 모두 검사한다. 참가자가 들어오며 발생하는 별도 알림은 이 시험의 일정 수신 큐에서 제외한다. 20인 단계에서는 1인 탈퇴 후 다음 알림을 나머지 19명만 받는지도 확인한다.

성공 시 아래 명령으로 합성 세션 정보 없이 요약한다. 실패한 결과는 XML의 실패 원인을 먼저 확인한다.

```sh
python3 "$D/summarize_lab.py" apps/spring-api/build/test-results/test/*PlannerHttpTests.xml out/planner-lab/samples.csv
```

## 고빈도 검색과 독립 JVM 장애 복구

전국 릴리스와 PLANNER_VERIFY_SEARCH=1, PLANNER_SEARCH_RUNS=20을 함께 사용하면 6개 키워드의 기존 GIN과 정렬 선조회 SQL을 교대 측정한다. RANK 출력의 첫 수치 쌍은 기존 p50·p95, 두 번째 쌍은 변경 p50·p95다. HTTP 45개 페이지 검증은 테스트 XML의 RANK HTTP 출력을 본다.

독립 프로세스 시험은 같은 폴더의 docker_load.py에 전국 파일을 넘기지 않고 별도로 실행한다. 현재 셸의 D는 위의 경로다.

```sh
PLANNER_FORK_TEST=1 out/prdtools/.venv/bin/python "$D/docker_load.py"
```

테스트 전용 JVM과 임시 PostGIS·Redis만 사용한다. 제어용 HTTP 경로는 없다. 워커 A가 실제 Outbox claim을 커밋한 시점에 강제로 종료한다. B가 임대를 회수해 발행한 뒤 A를 새로 띄우고 B도 종료한다. RECOVERY 로그와 BUILD SUCCESSFUL을 확인한다. DB 표본은 out/planner-failover/samples.csv에 남는다. 실행 중에는 동일 시험을 중복 기동하지 않는다.
