# 여행 플래너 장애 판단과 관리자 연동

## 관리자 화면에 붙일 값

관리자 권한으로 GET /api/v1/admin/dashboard/planner 를 호출한다. Authorization 헤더에 기존 관리자 Bearer 토큰을 사용한다. 응답은 no-store다. 화면이 보일 때만 10초 간격으로 직전 요청 완료 후 갱신한다. 401은 재인증, 403은 권한 확인, 네트워크 오류는 조회 실패로 표시한다. 마지막 성공 시간을 함께 보여준다.

- 상단에 state와 DB 관측 시각 sampledAt을 노출한다. UNKNOWN은 첫 조회 전, 조회 실패 또는 20초 이상 지난 표본이다. pending과 oldestSeconds가 없으면 ‘확인 불가’로 표시한다.
- CRITICAL은 가장 오래된 미발행 건이 30초 이상 밀린 상태다. WARNING은 5초 이상 지연, Redis 구독 미완료 또는 최근 60초 내 발행 재시도·구독 오류·전달 실패·처리된 서버 오류다. 나머지는 OK다. 상태 전환 로그는 5초 주기라 짧은 장애는 카운터로 확인한다.
- subscriber는 두 채널 구독 완료 시 SUBSCRIBED다. CONNECTING, DISCONNECTED, LOCAL_ONLY를 구분한다. 구독 상태만으로 실제 전달을 보장하지 않는다.
- localSockets와 localPlans는 응답한 서버의 연결 및 방 수다. 사용자 수와 다르다. sinceStart는 해당 프로세스 기동 후 누계다. 로드밸런서 뒤에서 연속 응답의 차이를 계산하지 않는다. 전체 추세는 Grafana에서 본다.

## 원인별 대응

1. 저장 실패 시 응답 requestId로 planner_request_failed 로그를 찾는다. SERVER_ERROR는 플래너에서 처리한 5xx 범위다. 전체 HTTP 5xx와 예외 로그도 함께 확인한다. CONFLICT는 409다. 최신 revision을 다시 읽고 미반영 편집을 확인한다.
2. 저장됐지만 동행에게 안 보이면 pending, oldestSeconds, PUBLISH_RETRY, SUBSCRIBER_FAILURE 순서로 본다. DB 조회가 안 되면 먼저 연결 풀과 느린 쿼리를 확인한다. Redis 연결과 워커 재시도를 복구하고 미발행이 줄어드는지 확인한다. 임의로 published_at을 채우지 않는다.
3. 미발행이 없어도 수신자가 놓칠 수 있다. DELIVERY_FAILURE 및 planner_socket_failed, planner_delivery_failed를 확인한다. 재접속 후 changes를 조회해 최신 revision과 대조한다. CURSOR_DROP은 일시적 위치 신호라 재생하지 않는다. 토큰, 좌표, 채팅 본문은 로그나 지표 라벨에 넣지 않는다.

## 배포 전 관측 경로 검증

- ONMARU_OTLP_METRICS_ENABLED 기본값은 false다. 스테이징에서 OTEL_EXPORTER_OTLP_METRICS_ENDPOINT와 인증 설정을 주입한다. 수집기에서 deployment_environment와 instance를 유지하고 점을 밑줄로 변환한 이름, events_total 누적 카운터, kind 라벨을 실제 쿼리로 대조한다. 환경별로 별도 데이터 소스를 쓰면 선택한 환경과 일치시킨다.
- observability/grafana/dashboards/onmaru-planner.json을 가져와 Prometheus와 환경을 선택한다. 공유 DB 대기는 max, 소켓은 sum으로 집계한다. observability/grafana/alerts/planner.rules.yml은 Prometheus용이다. 전체 표본 소실 규칙의 production을 대상 환경에 맞춰 배포한다. 일부 인스턴스 소실은 별도 인프라의 기대 복제본 수와 비교한다.
- 두 서버에 각각 접속해 편집 반영을 확인한다. 격리된 스테이징에서 Redis 중단, 수집기 중단을 따로 재현한다. 경보 발생과 복구 통지가 담당자에게 도착하는지, 로그 검색과 DB·클라이언트 revision 일치까지 확인한다. 대시보드 파일 등록만으로 알림이 전송되지는 않는다.

## 2026-12-28 로컬 검증

Docker 통합 시험에서 Redis 일시 중단 후 PUBLISH_RETRY 기록과 OK → WARNING → OK 전환을 확인했다. 단일 JVM의 두 서버 컨텍스트에서 70초간 저장·재조회 1,255건, 고유 revision 수신 1,255건, HTTP 두 요청 합산 p95 52.66ms였다. 별도 커서 24건은 소켓 도착 p95 93.14ms였다. Grafana 11.6에서 패널 7개 로드, promtool에서 Outbox 경보 발생·해제 확인. 운영 수집과 수신자 통지는 미검증이다.
