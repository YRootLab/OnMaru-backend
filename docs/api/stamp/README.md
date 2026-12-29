# 온마루 수결첩 개발 인계

2026-12-28 · [이슈 #1009](https://github.com/YRootLab/OnMaru-backend/issues/1009) · feature/1009-stamp-rewards

**OpenAPI 1.4.0 · 11개 작업**을 구현했습니다. 기존 응답의 schemaVersion은 1.3입니다. 배포 전에는 예시 JSON을 사용하세요. 연동 환경에서 /v3/api-docs/06-stamp-book 그룹과 V080 적용 여부를 확인하세요.

- [웹 시작](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=400-2649) · [앱 시작](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=400-3004) · [선물](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=403-2175) · [인장 제작 규격](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=412-2235)
- [OpenAPI 1.4.0](../../contracts/openapi/hanok-stamps.openapi.yaml) · [FE 예시 JSON](examples.json) · [이미지 매핑](assets.example.json)
- [ERD 확대](stamp.svg) · [ERD PDF](stamp.pdf) · [BE 처리 순서와 검증](backend.md)
- [기존 체크인·랭킹 인계서와 TypeScript 예제](../../toFE/hanok-stamp-book-api-handoff-2026-09-26.md)

## FE가 먼저 연결할 순서

모든 경로는 /api/v1 기준입니다. 예시 JSON의 장소 ID는 가상입니다. 실제 체크인에는 카탈로그의 공개 placeId를 사용합니다.

|피그마 화면|현재 요청|렌더링과 다음 행동|
|---|---|---|
|W0·M0 비회원|GET /stamps|공개 목록을 sortOrder 순서로 표시합니다. 개인 수집률은 숨기고 체크인 시 로그인합니다.|
|W0·M0 회원|GET /me/stamp-book|code로 합치고 summary와 collected를 사용합니다. 캐시는 계정별로 분리하고 로그아웃 시 삭제합니다. 개인 조회 실패를 미획득으로 덮지 않습니다.|
|D09 인장 상세|위 두 응답 재사용|조건은 conditionLabel, conditionType, requiredCount를 사용합니다. 획득일은 collectedAt, 최초 장소는 triggerPlaceId입니다. 장소가 없어져도 날짜와 인장은 유지합니다.|
|W1·M1 조건 → W2·M2 현장|POST /places/{placeId}/check-ins|로그인 후 선택한 장소로 복귀합니다. 버튼을 누른 순간에만 위치를 요청합니다. 거절 시 브라우저 설정 안내 후 재시도합니다.|
|W3·M3 → W4·M4|201 또는 200|201은 새 방문입니다. newAwards가 비어 있으면 방문만 안내하고 여러 개면 모두 표시합니다. 200은 동일 구간 방문입니다. summary를 반영하고 내 수결첩을 재조회합니다.|
|W5·M5 실패|기존 오류 코드|정확도 부족은 재측정, 거리 초과는 장소 접근, 404는 후보 재선택, 429는 Retry-After까지 대기합니다.|
|랭킹|GET /stamps/leaderboard, GET·PUT /me/stamp-ranking|참여 동의 후에만 공개합니다. 방문일, 선물, 실명, 위치는 노출하지 않습니다.|

회원 요청에는 credentials: include를 사용합니다. 쓰기 전에 GET /auth/csrf 응답의 token을 X-CSRF-TOKEN으로 전달합니다. 체크인에는 Idempotency-Key로 새 UUID를 보냅니다. 랭킹 변경은 기존 계약을 따릅니다. 원시 위도·경도를 분석 이벤트, 로그, 영속 저장소에 남기지 않습니다.

**재시도 구분** — 응답만 유실되면 같은 키와 같은 본문으로 재시도해 원래 201을 다시 받을 수 있습니다. checkIn.id로 중복 축하를 막습니다. 위치를 새로 측정하면 새 키를 발급합니다. 같은 키에 다른 요청으로 409가 나면 재조회 후 다시 시작합니다. 401은 로그인, 403 CSRF_INVALID는 토큰 갱신 후 한 번만 재시도합니다.

## 인장 도안 인계

도안 관리는 FE 정적 에셋으로 시작합니다. 현재 1.3 스키마는 추가 필드를 금지합니다. 응답에 임의의 imageUrl을 추가하지 않고 기존 code를 assets.example.json의 키로 씁니다. Figma의 배치 순서, 이름, iconName, DB 정렬 순서는 키로 쓰지 않습니다.

|표시명|고정 코드|판정 지역 코드 / 특별 조건|Figma 원본|
|---|---|---|---|
|북촌|stamp_bukchon|kr-11-jongno|373:2594|
|은평|stamp_eunpyeong|kr-11-eunpyeong|373:2596|
|수원|stamp_hwaseong|kr-41-suwon|373:2601|
|강릉|stamp_gangneung|kr-42-gangneung|373:2603|
|아산|stamp_oeam|kr-44-asan|373:2604|
|전주|stamp_jeonju|kr-45-jeonju|373:2597|
|구례|stamp_unjoru|kr-46-gurye|373:2606|
|안동|stamp_andong|kr-47-andong|373:2607|
|경주|stamp_yangdong|kr-47-gyeongju|373:2609|
|제주|stamp_jeju_seongup|kr-50-seogwipo|373:2611|
|달빛 야행인|stamp_night_hanok|18시 이상 또는 06시 미만 KST|373:2599|
|팔도어보|stamp_national_master|지역 인장을 얻은 서로 다른 5개 권역|373:2612|

1. **미확정** — 매핑 값 null은 정상 상태입니다. sealText와 color로 대체하고 이름과 획득 여부를 텍스트로 제공합니다. 원본 도안이 없는 보상에는 선물 이름과 기본 아이콘을 표시합니다. 누락, 404, 디코딩 실패도 같은 규칙을 적용합니다.
2. **교체** — 동료가 86×86 투명 원본을 확정하면 code.svg로 내보냅니다. 외부 참조·스크립트가 없는지 검사한 뒤 정적 이미지로 불러옵니다. 인라인 HTML 삽입은 피합니다. PNG 대체본은 172×172를 권장합니다. 선물의 프로필·표지·엽서는 인장 규격과 별개입니다.
3. **배포** — FE 빌드가 내용 해시를 붙여 예를 들어 /assets/stamps/stamp_jeonju.42ab71cd.svg를 생성합니다. 같은 출처 경로만 사용합니다. 파일을 먼저 배포한 뒤 매핑 한 항목과 revision을 바꿉니다. 해시 파일은 1년 immutable, 독립 배포하는 매핑은 ETag 재검증을 사용합니다. 이전 파일은 구버전 클라이언트와 롤백 기간 동안 유지합니다.
4. **회귀 확인** — 12종 코드 집합과 매핑을 비교하고 웹·앱 목록, 상세, 완료 모달, 미획득 흐림, 확대 화면을 비교합니다. 실패하면 매핑만 이전 버전으로 되돌립니다. 기존 수집자도 최신 도안을 보며 획득일, 권역, 수집률은 변하지 않습니다. Figma 수정이 앱 배포로 자동 반영되지는 않습니다.

## 활동일과 선물 연동

기존 /me/stamp-book은 유지합니다. 환경별 기능 플래그를 기본 OFF로 두고 API가 준비된 환경에서만 아래 요청을 보냅니다. 보상 조회가 실패해도 수결첩은 계속 보여 줍니다.

|화면|요청|기대 동작|
|---|---|---|
|지도·플래너·K-마루|GET /stamps/eligibility?placeIds=p-a,p-b|후보 최대 30개를 조회합니다. eligible이 참일 때만 인증 CTA를 노출합니다. regionCodes는 획득 후보 인장 코드입니다.|
|W6·M6 방문 선물|GET /me/stamp-rewards|visitDays와 creditedToday를 표시합니다. 다음 목표까지 max(0, requiredDays − visitDays)일입니다. 120일 이후에도 미수령 선물을 남깁니다.|
|W7·M7 수령|POST /me/rewards/{code}/claim|프로필·표지는 {"equip":true}로 수령 및 적용합니다. 엽서는 {"equip":false}로 보관합니다. 나중에 받기는 요청 없이 닫습니다.|
|W8·M8 → W9·M9|PUT /me/stamp-rewards/equipment/{slot}|이미 소유한 선물 변경은 {"code":"smile_profile"}처럼 보냅니다. {"code":null}은 기본값 복원입니다. 장착은 회원 프로필의 기본 사진을 덮어쓰지 않는 온마루 표시 설정입니다.|
|소리마루|PUT /me/stamp-rewards/listening|재생 시작과 진행을 알립니다. completed가 true이면 선물함을 다시 읽습니다.|

**활동일**은 한국 시간으로 매일 첫 성공 한 건입니다. 현장 체크인, 공개 방문 후기 등록, 해설 90% 듣기, 장소가 있는 첫 플랜 저장, 플랜별 첫 일기 생성 성공이 대상입니다. 단순 진입과 일정 편집은 제외합니다. 플랜과 일기는 #1008 선적용 환경에서 동작합니다. 각 활동 완료 후 선물함을 다시 읽고 AVAILABLE이 새로 생겼을 때만 모달을 띄웁니다.

**쓰기 요청**에는 CSRF 토큰과 Idempotency-Key를 함께 보냅니다. 재생 시작 예시는 `{"sessionId":"3293c8ac-d6ac-45e6-852b-c4b9ce580530","storyId":"odii-story-example","positionSeconds":0}`입니다. 실제 해설 ID를 사용하고 시작 응답 후 재생합니다. 같은 sessionId로 약 15초마다 및 종료 시 정수 초를 순서대로 전송합니다. 진행마다 새 멱등 키를 사용하고 전송 실패 시에만 같은 키를 재사용합니다. 한 회원당 마지막 세션 하나만 유지합니다. 30초 초과 점프, 역행, 실제 경과 시간 초과로 409 PLAYBACK_RESTART가 오면 다음 처음 듣기에서 새 UUID와 0초로 시작합니다. 422 DURATION_UNKNOWN이면 적립 안내를 숨기고 재생은 유지합니다.

LOCKED는 조건만 표시하고 AVAILABLE은 수령 가능, CLAIMED는 보유로 표시합니다. equipped는 별도 상태입니다. 시연용 90·120일 미리보기는 지급 요청을 보내지 않습니다. 서버가 반환한 전체 상태로 교체합니다. UI가 먼저 선물을 지급하지 않습니다.

**연동 예시** — examples.json의 catalog + book + before로 3/12, 2/5권역, 누적 29일을 표시합니다. 전주를 이미 획득한 사용자가 19시 30분 첫 야간 인증에 성공하면 created로 4/12, 33%, 2/5권역이 됩니다. 선물함을 다시 읽어 available의 30일 선물을 제시합니다. claimed에서는 프로필이 적용되고 다음 선물까지 60일이 남습니다. 같은 구간의 duplicate는 축하와 일수 증가가 없습니다.

재생 요청에서 400은 재생 위치와 UUID 형식을 확인합니다. 404는 해설을 다시 선택하도록 안내하고 503은 카탈로그 복구 후 재시도합니다. 실패 응답으로 활동일을 올리지 않습니다.

## 지도 후보와 현장 인증 판정 (#1013)

1. 현재 지도 범위의 `GET /api/v1/map/info/places?category=HANOK&limit=20&bbox=west,south,east,north`에서 받은 공개 placeId를 중복 제거합니다. 지도 분류만으로 인장을 약속하지 않습니다.
2. 최대 30개씩 `GET /api/v1/stamps/eligibility?placeIds=...`로 조회한 뒤 placeId로 결합합니다. eligible이 true인 곳만 인증 후보로 표시합니다. 특정 지역 인장을 안내할 때에는 regionCodes에 해당 인장 code가 있는지 확인합니다. 고정 추천 ID는 사용하지 않습니다. 503은 일시적 조회 실패로 표시하고 이전 지역의 응답을 현재 지도에 적용하지 않습니다.
3. 미리보기와 체크인은 같은 활성 카탈로그의 공개 ID, 한옥 분류, 좌표와 지역을 확인합니다. 지역 코드가 없는 기존 장소는 서버에 저장된 주소 첫 두 행정구역이 수결첩 권역과 명확히 일치할 때만 해당 권역으로 연결합니다. 주소를 FE에서 해석하거나 전송할 필요가 없습니다.
4. 실제 위치, 정확도, 중복 방문, 야간 및 팔도어보 조건은 인증 요청 시 서버에서 판정합니다. regionCodes는 지역 인장 후보만 포함하며 획득 결과는 newAwards를 사용합니다.
