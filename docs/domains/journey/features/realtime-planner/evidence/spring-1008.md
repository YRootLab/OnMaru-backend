> 최신 결과는 [Docker 통합 시험과 API 점검](../evidence/docker-1008.md)에서 확인한다. 아래 수치는 이전 단계 기준이다.

# #1008 여행 플래너 서버 인수 시험

2026-12-28 · 로컬 실측 · [FE 연결](../contracts/fe-handoff.md) · [전체 DBML](../../../../../database/schema.dbml) · [부하 실행기](../../../../../planning/map-collab/planner-draft/spring_load.py)

## 저장부터 동행 반영까지

플랜 생성 시 소유자와 방 상태를 검사하고 일반 방을 장기 PLANNER로 전환한다. 편집은 POST /api/v1/trip-plans/{planId}/commands가 담당한다. 방문·시간·동선, 날짜별 버전, 전체 revision과 trip_events를 PostgreSQL 한 트랜잭션으로 기록한다. preview는 결과를 계산한 뒤 롤백한다. 응답이 끊기면 같은 요청 본문과 opId로 재전송한다. 같은 회원과 지문을 가진 성공 요청은 활성 멤버십을 확인한 후 잠금 없이 응답을 재생한다. 최초 요청끼리 경쟁하면 행 잠금 후 원장을 다시 검사한다.

서버는 아직 발행되지 않은 플랜별 선두 이벤트를 SKIP LOCKED로 선점한다. 임대는 30초, 기본 폴링 간격은 250ms, 한 번에 최대 32회다. Redis Pub/Sub 게시 후 ACK를 기록한다. 게시 후 ACK 전 장애는 중복을 만들 수 있다. 구독자별 수신 보장은 없으므로 PLAN_HEAD 및 changes로 복구한다. Redis URL을 생략하면 해당 인스턴스에만 전달된다. 지도 커서의 세션 집계는 단일 서버 범위다. 복수 인스턴스에서 커서를 공유하려면 방 단위 라우팅 또는 별도 중계가 필요하다.

## 실측

로컬 macOS의 한 JVM에서 별도 Spring 컨텍스트 두 개와 임의의 Tomcat 포트 두 개를 열었다. A에 HTTP 요청을 보내고 B로 동행 소켓을 연결했다. B의 outbox 폴링 간격은 120초로 설정했다. 같은 임시 PostgreSQL과 Redis를 사용한다. 테스트 풀은 서버당 최대 12개다. 각 반복의 지연은 HTTP 클라이언트 요청부터 응답 파싱·검증까지 측정했다. 두 서버 시험은 2회 실행했으며 단위는 ms다.

|부하|p50|p95|p99|
|---|---:|---:|---:|
|풀 도입 전 단일 서버, 조회 60 + 동일 저장 60|71.69|707.12|738.90|
|풀과 재생 최적화 후 단일 서버, 같은 구성|10.31|20.36|27.58|
|두 서버, 조회 60 + 동일 저장 60|9.06|30.12|42.25|
|두 서버, 매번 새 opId·새 revision으로 제목 변경 120건 순차|3.93|6.42|8.27|
|두 서버 재검증, 조회 60 + 동일 저장 60|11.13|24.37|30.21|
|두 서버 재검증, 순차 변경 120건|3.90|5.36|7.21|

- 재검증에서는 캐시 금지 헤더까지 확인했다. 잠금 대기는 10개, 경합 결과는 1건 성공과 11건 충돌이었다. 쓰기 합계 494.18ms, 이후 동행 확인까지 727.12ms였다.
- 혼합 시험은 12스레드다. 같은 방문은 한 건만 생성됐다. 실제 새 쓰기 처리량과 구분한다. 풀과 재생 경로가 함께 변경됐고 운영 DataSource는 DriverManager 방식이어서 이 수치를 운영 개선율로 사용할 수 없다.
- 의도적으로 플랜 행을 잠근 뒤 12개 변경을 경합시켰다. pg_stat_activity에서 Lock 대기 11개를 관측했다. 잠금 해제 후 1건 성공, 11건 409, revision 증가량 1이었다. 대기 수는 한 시점의 표본이다. [잠금 대기 시간 측정](load-1008.md)은 별도 실험이다.
- 후속 120개 쓰기에 510.93ms가 걸렸다. 마지막 응답부터 동행이 경합 승자 포함 121개 고유 revision을 모두 수신하고 HTTP로 최종본을 확인하기까지 490.38ms가 더 걸렸다. 이 값은 전체 대기열이 비워지는 시간이며 개별 커서 지연과 구분한다.
- 893,199건 적재 후 H3 해상도 4의 셀 131개, 전주 500m 음식점 10개, 추천 후보 5개를 검사했다. 그중 실제 검색 결과의 ID와 카탈로그 버전으로 저장하고 동행 계정으로 이름을 대조했다. 이 표본으로 전국 모든 분류의 완전성을 판단할 수 없다.
- 비회원 접근 차단, 미리보기 롤백, 자정을 넘는 방문 거절, 날짜 간 이동, 잘못된 재전송 거절, 임대 WS 알림, 개인 보관본 분리, 일기 재요청과 실패 환급 중복 방지도 검사했다.

## 재현과 설정

저장소 루트에서 Python 환경에 psycopg를 설치하고 같은 bin에 redis-server를 준비한다. 첫 인수는 initdb·pg_ctl이 있는 디렉터리다. 두 번째 인수는 import_grid.py가 읽는 지역 데이터 SQLite이며 생략하면 전국 검색 단계가 빠진다. 개인 키와 DB 원본은 저장소에 넣지 않는다.

```sh
D=docs/planning/map-collab/planner-draft
out/prdtools/.venv/bin/python "$D/spring_load.py" out/semas/pgtest/node_modules/@embedded-postgres/darwin-arm64/native/bin out/semas/grid1008.db
grep -E 'HTTP mixed|NATIONAL|CONTENTION|UNIQUE writes' apps/spring-api/build/test-results/test/*PlannerHttp*xml
```

Spring 설정은 onmaru.planner.redis-url, onmaru.planner.channel, onmaru.planner.poll-ms, onmaru.planner.kakao-key, onmaru.planner.diary-url이다. 환경별 Redis 채널을 분리한다. 카카오 키 미설정 시 503이다. 조회 전용 결과는 저장하지 않는다. 추천 후보는 자체 카탈로그로 한정한다. 사용자가 선택하면 addVisit으로 다시 유효성을 검사한다. 생성형 추천 대화와 이력은 이 후보 조회에 포함되지 않는다.

일기 생성기는 HTTPS POST로 places 배열에 카탈로그 방문명만 받는다. Idempotency-Key는 jobId다. 성공은 HTTP 200 및 장면 4개 배열이다. 각 항목은 title 1~80자, body 500~900자, HTTPS imageUrl이다. 유효한 결과만 월 이용량으로 전환한다. 요청 타임아웃은 90초, 작업 만료는 15분이다. 배포 시 신뢰하는 내부 생성기 주소와 서비스 인증, 이미지 출처 검증을 확인한다.

## 릴리스 전 남은 검증

인증 회원·Origin 정책·기존 핀 actor는 대역을 썼다. 임시 DB는 V058·V074와 최소 참조 테이블을 사용했다. 실제 로그인·CSRF, 초대 링크, PostGIS 전체 Flyway 이력, 실제 카카오와 생성기, 외부 네트워크에서의 커서 지연, Redis 장애와 장시간 트래픽은 별도 검증 대상이다. Docker 데몬 연결 실패로 기존 V058 Testcontainers 5개를 실행하지 못했다. Swagger는 경로 수준을 대조했다. 정적 입력 스키마와 모든 런타임 오류 응답이 일치한다는 의미는 아니다.

## Spring /v3/api-docs 경로 대조

|작업|경로|Spring REST 대조|
|---|---|---|
|createMapRoom|POST /map-rooms|기존 경로 · DTO 확인 필요|
|listMyMapRooms|GET /map-rooms/mine|기존 경로 · DTO 확인 필요|
|joinMapRoomByInvite|POST /map-rooms/joins|기존 경로 · DTO 확인 필요|
|getMapRoom|GET /map-rooms/{roomId}|기존 경로 · DTO 확인 필요|
|closePlannerRoom|DELETE /map-rooms/{roomId}|기존 경로 · DTO 확인 필요|
|getMapRoomSnapshot|GET /map-rooms/{roomId}/snapshot|기존 경로 · DTO 확인 필요|
|issueMapRoomInvite|POST /map-rooms/{roomId}/invites|기존 경로 · DTO 확인 필요|
|revokeMapRoomInvite|DELETE /map-rooms/{roomId}/invites/{inviteId}|기존 경로 · DTO 확인 필요|
|addMapRoomPin|POST /map-rooms/{roomId}/pins|기존 경로 · DTO 확인 필요|
|removeMapRoomPin|DELETE /map-rooms/{roomId}/pins/{pinId}|기존 경로 · DTO 확인 필요|
|connectMapRoomRealtime|GET /map-rooms/{roomId}/ws|WS 별도 확인|
|createPlan|POST /map-rooms/{roomId}/trip-plans|기존 경로 · DTO 확인 필요|
|findRoomPlan|GET /map-rooms/{roomId}/trip-plans|기존 경로 · DTO 확인 필요|
|readPlan|GET /trip-plans/{planId}|기존 경로 · DTO 확인 필요|
|editPlan|POST /trip-plans/{planId}/commands|기존 경로 · DTO 확인 필요|
|listChanges|GET /trip-plans/{planId}/changes|기존 경로 · DTO 확인 필요|
|listLeases|GET /trip-plans/{planId}/leases|기존 경로 · DTO 확인 필요|
|acquireLease|POST /trip-plans/{planId}/stops/{stopId}/lease|기존 경로 · DTO 확인 필요|
|renewLease|PUT /trip-plans/{planId}/stops/{stopId}/lease|기존 경로 · DTO 확인 필요|
|releaseLease|DELETE /trip-plans/{planId}/stops/{stopId}/lease|기존 경로 · DTO 확인 필요|
|saveMemo|PUT /trip-plans/{planId}/stops/{stopId}/memo|기존 경로 · DTO 확인 필요|
|reviewPlan|GET /trip-plans/{planId}/review|기존 경로 · DTO 확인 필요|
|saveExport|POST /map-rooms/{roomId}/trip-plan-exports|기존 경로 · DTO 확인 필요|
|listExports|GET /me/trip-plan-exports|기존 경로 · DTO 확인 필요|
|getExport|GET /me/trip-plan-exports/{exportId}|기존 경로 · DTO 확인 필요|
|requestDiary|POST /me/trip-plan-exports/{exportId}/diaries|기존 경로 · DTO 확인 필요|
|getDiary|GET /me/diary-jobs/{jobId}|기존 경로 · DTO 확인 필요|
|previewPlan|POST /trip-plans/{planId}/preview|기존 경로 · DTO 확인 필요|
|listMyPlans|GET /me/trip-plans|기존 경로 · DTO 확인 필요|
|leavePlannerRoom|DELETE /map-rooms/{roomId}/members/me|기존 경로 · DTO 확인 필요|
|removePlannerMember|DELETE /map-rooms/{roomId}/members/{memberId}|기존 경로 · DTO 확인 필요|
|transferPlannerOwner|PUT /map-rooms/{roomId}/owner|기존 경로 · DTO 확인 필요|
|searchLocalPlaces|POST /planner/places/kakao/search|기존 경로 · DTO 확인 필요|
|searchCatalogPlaces|POST /planner/places/catalog/search|기존 경로 · DTO 확인 필요|
|getPlannerRegionCoverage|GET /planner/places/coverage|기존 경로 · DTO 확인 필요|
