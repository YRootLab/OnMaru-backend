> 최신 결과는 [Docker 통합 시험과 API 점검](../evidence/docker-1008.md)에서 확인한다. 아래 수치는 이전 단계 기준이다.

> 아래는 초기 기준선이다. [Spring 구현과 후속 시험](../evidence/spring-1008.md)을 먼저 확인한다.

# 여행 플래너 구현 점검 · #1008

2026-12-28 로컬 Spring 부팅 기준. [FE 전달문](../contracts/fe-handoff.md) · [DBML](../../../../../database/modules/planner.dbml) · [저장 규칙](../contracts/api-and-data-contracts.md)

기존 지도 방은 초대와 핀 공유가 중심이다. 새 플래너는 방에 공동 일정 하나를 붙이고, 방문별 시간과 위치를 편집한 뒤 각자 개인 보관본을 만드는 모델이다. 현재 REST 경로 9건이 일치한다. 플래너 신규 REST 25건과 WS 확장 1건은 완료 처리하지 않는다. 경로만 같아도 응답 필드와 권한이 다를 수 있다.

## 먼저 개발할 순서

1. **DB와 권한** · V058 기반 격리 리플레이를 실제 마이그레이션으로 전환하기 전 map_rooms.expires_at이 null인 PLANNER를 기존 만료 배치·조회·인증·세션 코드 모두에서 구분한다. 기존 MAP 72시간과 초대 72시간은 유지한다. 기존 방의 핀을 임의로 방문으로 변환하지 않는다. 플랜 생성·조회·초대 재진입을 두 계정으로 검증한다.
2. **첫 저장** · 방 회원 확인 → plan 행 잠금 → actor와 opId, 정규화한 요청 지문 대조 → day_version 확인 → 일정 계산과 stop·leg 변경 → revision 증가와 trip_events 기록을 한 트랜잭션에 넣는다. 이전 응답 재생은 버전 충돌보다 먼저 처리한다. DB에 방문만 남거나 이벤트만 남으면 실패다. 먼저 1일차 추가와 날짜 간 이동을 구현한다.
3. **실시간 전파** · 기존 핀 seq와 플랜 revision을 분리한다. planner=1 협상 성공과 세션 인가 후에만 PLAN_READY를 보낸다. PLAN_FOCUS는 회원·날짜·방문 소속 확인 후 전파한다. 단일 인스턴스에서 지연·중복·역순·권한 회수를 검증한 뒤 복수 서버에서 Redis Pub/Sub 중계와 유실 복구를 시험한다. 접속자 수는 회원 단위로 합친다. 커서와 임대는 구분한다.
4. **Outbox** · PlannerOutbox.claim은 plan별 미발행 선두만 30초 임대한다. 시도 번호로 늦은 ACK를 거부한다. 전송에는 Change만 포함한다. 성공 후 acknowledge를 호출할 워커, 재시도 지연·경보, replica별 팬아웃은 미연결이다. 발행과 ACK 사이 종료 시 재전송하므로 구독자는 planId와 revision으로 중복을 제거한다. 선두가 막히면 같은 플랜만 지연돼야 한다.
5. **지도·온이** · 아래 후보 경계와 승인된 조회를 연결한 뒤 S48~50 대화·이력·선택 계약을 추가한다. 미지원 지역과 결과 없음은 구분한다. 이후 개인 내보내기, 일기, PDF, 비로그인 복귀, 추방 및 소유권 이전을 검증한다.

## 지도 데이터만 사용하는 추천

- 기존 지도 조회 결과에서 서버가 직접 확인한 공개 placeId를 사용한다. 사용자 입력 ID, 상호 문자열, 지도 픽셀은 승인 근거가 아니다. 카탈로그 활성 발행본의 공개 ID로 조인한다. map_room_pins를 모든 후보로 복제하지 않는다.
- PlannerMapCandidates는 지도에 보이는 ID ∩ 승인 목록에서 제외 목록을 빼고 최대 100개 ID를 조회 조건으로 전달한다. region과 category가 일치하며 유효 좌표를 가진 최대 5곳을 반환한다. 현재 JdbcPlaceQueryAdapter의 ApprovedPlaceReader는 kto-korean-tour의 PUBLISHED·ACTIVE만 읽는다. SEMAS 색인과 한옥 전용 자료가 이 경로에 자동 통합되지 않는다.
- 기존 내부 journey_execute_approved_lookup의 QueryGrant 검증과 canonicalFields 허용 목록을 유지한다. 새 후보 필터는 서버 내부용이며 아직 컨트롤러에 주입하지 않았다. AI에는 승인된 필드만 전달한다. 지도 라벨과 위치는 서버가 복원한다. 카카오 결과, 개인 메모, 참가자 커서와 사용자 직접 입력은 전달하지 않는다.
- 추가 계약 제안은 POST /trip-plans/{planId}/suggestions에 dayId, regionCode, category, 지도 범위, 기존 대화 식별자와 질문을 받는 방식이다. 회원·대화 소유권을 검사하고 사용자별로 격리한다. 응답에는 suggestionId, 기준 revision, 후보별 placeId와 발행 버전, 추천 이유를 둔다. 모델이 만든 미승인 ID는 버린다. 무결과 시 지역 변경 또는 직접 입력을 제공한다. 개인 대화 원문은 공동 이벤트에 넣지 않는다. 이 제안은 Swagger 35건 외 범위다.
- 사용자가 선택한 후보만 preview와 commands로 전달한다. PlaceInput과 동일한 형태로 재조회한다. SEMAS는 catalogRevisionId 필수다. 변경된 발행본은 409로 재선택하고 승인 전에는 일정과 지도에 확정 POI를 만들지 않는다.

## 검증 기록과 한계

- 기존 3인 WebSocket 통합 테스트와 20명 모의 세션 검사를 구분한다. 모의 세션당 100회 입력 뒤 강제로 한 번 flush했다. 각 참가자에게 회원별 최신 20개가 한 묶음으로 전달되고 다른 방에는 전달되지 않았다. 이전 탭 종료와 배치 교체도 검사했다. 실제 20개 브라우저의 지연 측정은 남았다.
- 격리 PostgreSQL에서 날짜별 동시 동일 요청 16개가 생성 1, 재생 15로 끝났다. 다른 본문은 거부했다. 이후 16스레드로 날짜별 재생 80과 충돌 80을 실행했다. 최종 실행의 연결 포함 p50/p95는 첫날 19.36/29.43ms, 둘째 날 20.52/28.30ms다. 테스트용 최소 카탈로그를 썼다. HTTP 처리량이나 신규 쓰기 성능으로 인용하지 않는다.
- 동일 SQL로 8개 작업자의 선두 경쟁, 임대 만료 모사, 오래된 ACK 거부와 순차 소진을 확인했다. JDBC 매핑과 실 Redis 전송은 미검증이다.
- 다음 부하 시험은 1·5·20인, 단일 인기 방과 100개 분산 방, 1·2개 서버를 각각 비교한다. 1분 예열 후 5분씩 3회 측정한다. 성공·충돌·재생별 p95/p99, 행 잠금 대기, 쿼리 수, 발행 대기 최고 연령, 전달 바이트와 최종 수렴 시간을 기록한다. 중복 방문·다른 방 노출·최종 버전 불일치 0건을 확인한 후 인덱스 및 중계 도입 전후를 비교한다.

## 실행 중인 Spring의 경로 대조

아래 표는 compare_runtime.py와 로컬 /v3/api-docs로 생성했다. 기본 경로는 /api/v1이다.

|작업|경로|Spring REST 대조|
|---|---|---|
|createMapRoom|POST /map-rooms|기존 경로 · DTO 확인 필요|
|listMyMapRooms|GET /map-rooms/mine|기존 경로 · DTO 확인 필요|
|joinMapRoomByInvite|POST /map-rooms/joins|기존 경로 · DTO 확인 필요|
|getMapRoom|GET /map-rooms/{roomId}|기존 경로 · DTO 확인 필요|
|closePlannerRoom|DELETE /map-rooms/{roomId}|경로 없음|
|getMapRoomSnapshot|GET /map-rooms/{roomId}/snapshot|기존 경로 · DTO 확인 필요|
|issueMapRoomInvite|POST /map-rooms/{roomId}/invites|기존 경로 · DTO 확인 필요|
|revokeMapRoomInvite|DELETE /map-rooms/{roomId}/invites/{inviteId}|기존 경로 · DTO 확인 필요|
|addMapRoomPin|POST /map-rooms/{roomId}/pins|기존 경로 · DTO 확인 필요|
|removeMapRoomPin|DELETE /map-rooms/{roomId}/pins/{pinId}|기존 경로 · DTO 확인 필요|
|connectMapRoomRealtime|GET /map-rooms/{roomId}/ws|WS 별도 확인|
|createPlan|POST /map-rooms/{roomId}/trip-plans|경로 없음|
|findRoomPlan|GET /map-rooms/{roomId}/trip-plans|경로 없음|
|readPlan|GET /trip-plans/{planId}|경로 없음|
|editPlan|POST /trip-plans/{planId}/commands|경로 없음|
|listChanges|GET /trip-plans/{planId}/changes|경로 없음|
|listLeases|GET /trip-plans/{planId}/leases|경로 없음|
|acquireLease|POST /trip-plans/{planId}/stops/{stopId}/lease|경로 없음|
|renewLease|PUT /trip-plans/{planId}/stops/{stopId}/lease|경로 없음|
|releaseLease|DELETE /trip-plans/{planId}/stops/{stopId}/lease|경로 없음|
|saveMemo|PUT /trip-plans/{planId}/stops/{stopId}/memo|경로 없음|
|reviewPlan|GET /trip-plans/{planId}/review|경로 없음|
|saveExport|POST /map-rooms/{roomId}/trip-plan-exports|경로 없음|
|listExports|GET /me/trip-plan-exports|경로 없음|
|getExport|GET /me/trip-plan-exports/{exportId}|경로 없음|
|requestDiary|POST /me/trip-plan-exports/{exportId}/diaries|경로 없음|
|getDiary|GET /me/diary-jobs/{jobId}|경로 없음|
|previewPlan|POST /trip-plans/{planId}/preview|경로 없음|
|listMyPlans|GET /me/trip-plans|경로 없음|
|leavePlannerRoom|DELETE /map-rooms/{roomId}/members/me|경로 없음|
|removePlannerMember|DELETE /map-rooms/{roomId}/members/{memberId}|경로 없음|
|transferPlannerOwner|PUT /map-rooms/{roomId}/owner|경로 없음|
|searchLocalPlaces|POST /planner/places/kakao/search|경로 없음|
|searchCatalogPlaces|POST /planner/places/catalog/search|경로 없음|
|getPlannerRegionCoverage|GET /planner/places/coverage|경로 없음|
