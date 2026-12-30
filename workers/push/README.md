# 여행 알림 운영

FE #490 · BE #1042. 기본 비활성. Flyway V081 적용 후 Spring의 ONMARU_PUSH_ENABLED=true, ONMARU_PUSH_PUBLIC_KEY를 설정한다. 워커는 Node 22 이상에서 npm ci 후 npm start를 매분 실행한다. 같은 두 변수와 DATABASE_URL, VAPID_SUBJECT(mailto 연락처), VAPID_PRIVATE_KEY가 필요하다. web-push generate-vapid-keys로 발급한 비밀 키는 워커의 비밀 저장소에만 주입한다. 키 변경 시 브라우저 재구독이 필요하다.

- GET /api/v1/me/web-push → publicKey. PUT 같은 경로에 endpoint, p256dh, auth를 보낸다. POST /api/v1/me/web-push/unsubscribe에 endpoint를 보낸다. 변경은 회원 세션과 CSRF 필수. 성공 204, 다른 회원의 기존 기기 등록은 409. 해지는 미발송 대기열도 삭제한다. 이미 전송 중인 알림은 도착할 수 있다.
- 월요일 10시 한국 시간, 저장 장소 신규 공개 후기와 3km 이내 신규 등록 축제, 참여 중인 방의 타인 편집(10분 단위), 첫 방문 고정 시각 10분 전을 집계한다. 출발 교통 시간은 추측하지 않는다. 장소 등록일은 행사 개최일과 다르다. 푸시에는 주제와 임의 식별자만 넣는다.
- 기기·주제·이벤트 중복 방지, 2분 임대, 회당 100건, 최대 5회 재시도 포함. 404/410은 구독 삭제. 전송 직후 장애는 중복 가능하므로 알림 tag로 대체한다. 만료 8일 후 삭제. 로그에 endpoint나 비밀키를 쓰지 않는다. 운영 전 실제 기기 수신 및 해지, 수집 쿼리 비용을 점검한다.
- 빈 로컬 전용 PostgreSQL에 마이그레이션 적용 후 PUSH_TEST_DB 환경 변수로 npm test 실행. 다른 구독이 있는 DB 사용 금지. 테스트 발송기는 외부 전송을 하지 않는다.
