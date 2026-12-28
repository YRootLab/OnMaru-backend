# 수결첩 서버 구현과 배포

![수결첩 데이터 관계](stamp.svg)

## 체크인과 인장 판정

- JdbcCheckInPlaceLookup은 현재 활성 데이터셋의 공개 placeId를 내부 ID로 변환합니다. ACTIVE이며 좌표가 있는 HANOK, HANOK_STAY, HANOK_CAFE, HANOK_EXPERIENCE만 허용합니다. 지도 고정 핀, 직접 입력 일정, 야경 30선 등록만으로 인증되지 않습니다.
- 위치 정확도는 0 초과 100m 이하입니다. 서버 계산 거리에서 정확도를 뺀 값이 200m 이하이면 통과합니다. 원문 좌표는 저장·반환하지 않습니다. 회원과 장소별 고정 15분 구간에 한 번, KST 하루 신규 체크인 30회까지 허용합니다. 17시 59분과 18시는 서로 다른 구간입니다.
- 지역 코드가 일치하거나 지역 코드 뒤에 하이픈이 붙은 하위 지역이면 매칭합니다. 야간은 서버 시각 18:00 포함, 06:00 제외입니다. 목록 밖 한옥도 해당합니다. 서울, 경기, 강원, 충청, 전라, 경상, 제주 중 5개 권역을 채우면 팔도어보를 받습니다. 북촌과 은평은 합쳐서 서울 한 권역입니다.
- 한 번에 지역·야간·전국 3개가 나올 수 있습니다. 새로 획득한 지역까지 합산합니다. 회원과 인장 코드 유일 제약이 재지급을 막습니다. 트리거 체크인은 회원까지 묶인 외래 키로 연결합니다. 수집률은 정수 내림이며 보상은 분모에서 제외합니다.
- 야경 30선이나 지역 추천은 콘텐츠입니다. eligibility는 공개 ID를 1~30개로 제한하고 한 번의 카탈로그 조회로 입력 순서대로 반환합니다. 누락은 NOT_FOUND, 비대상은 NOT_ELIGIBLE과 빈 배열입니다. 검증 시점이 달라질 수 있으므로 POST가 최종 권위입니다. 장소 영업·야간 개방 여부를 인증 가능 여부로 추론하지 않습니다.

## 활동일

V080는 기존 체크인에서 회원별 한국 날짜의 첫 기록만 이관합니다. 다른 활동의 과거 이력은 소급하지 않습니다. stamp_activity_days의 회원·날짜 기본 키와 회원·출처·원본 ID 유일 키로 중복을 막습니다. 원본 트랜잭션이 실패하면 적립도 취소됩니다. 이후 후기 삭제로 일수를 차감하지 않습니다.

|원본|적립 시점|원본 키|
|---|---|---|
|stamp_check_ins|신규 INSERT|체크인 ID|
|community_visit_reviews|PUBLISHED로 INSERT|후기 ID|
|trip_export_versions|경유지가 있는 플랜의 version 1 INSERT|export ID|
|diary_jobs|해당 export 최초 SUCCEEDED|export ID|
|stamp_listening|서버가 확인한 길이의 90% 최초 도달|재생 세션 ID|

해설 길이는 서버의 해설 조회 결과를 사용합니다. 서버는 경과 시간과 보고된 위치의 증가량을 확인합니다. 기기에서 실제로 소리가 재생됐는지까지 증명하지는 못합니다.

## 선물

|일수|code / slot|수령 후 사용|
|---|---|---|
|30|smile_profile / PROFILE|온마루 프로필 장식. 해제하면 기존 프로필로 복귀합니다.|
|90|hanok_cover / COVER|수결첩 표지. 지역 인장 디자인에는 영향을 주지 않습니다.|
|120|travel_postcard / POSTCARD|수령 행을 여행 기록에서 조회합니다. 장착할 수 없습니다.|

- 회원 API는 인증 세션에서만 회원을 결정합니다. 응답은 Cache-Control no-store입니다. 선물 쓰기는 CSRF와 UUID 멱등 키를 요구합니다. 기존 멱등 처리기를 사용하고 회원·메서드·경로·정규화 본문을 결합합니다. 같은 키와 다른 요청은 409입니다.
- 회원별로 identity_members 행을 SELECT FOR UPDATE하여 수령과 장착을 직렬화합니다. 정의·슬롯 확인 → 소유 확인 → 활동일 재집계 → 조건 충족 시 claim 삽입 → equip이 참이면 장착 upsert → 최신 상태 조회 → 커밋 순입니다. 활동일 확인과 claim을 분리해 실행하지 않습니다. 임계값은 서비스가 검증하고 DB는 소유와 슬롯을 강제합니다.
- 신규 수령은 201, 다른 키로 이미 받은 선물을 요청하면 200이며 이전 장착을 바꾸지 않습니다. 같은 키 재전송은 최초 응답 재생이므로 이후 상태가 바뀌었을 수 있습니다. 필요 시 GET으로 동기화합니다. 잠금은 409 REWARD_LOCKED, 미소유는 409 NOT_CLAIMED, 슬롯 불일치는 422 SLOT_MISMATCH입니다.
- PUT의 null은 해당 회원·슬롯 행만 삭제합니다. 보유 이력은 유지합니다. claim과 적용을 한 요청으로 수행하다 실패하면 둘 다 롤백합니다. 엽서는 구매나 외부 지급이 없는 개인 보관 항목으로 한정합니다.
- 사진 URL, 바이너리, Figma 토큰을 회원 행에 저장하지 않습니다. 이미지 수정 권한은 FE 배포 담당자에게만 둡니다. 향후 앱 재배포 없이 교체해야 할 때에만 버전이 있는 공개 매핑을 CDN으로 분리합니다. 현재 신규 외부 API 호출은 없습니다.

## 배포 점검

1. 공유 DB는 플래너 #1008 V075~079 적용 후 V080를 실행합니다. V080 단독 설치 시 플랜·일기 트리거는 생성되지 않습니다. 나중에 플래너를 추가하는 환경에는 별도 후속 마이그레이션이 필요합니다.
2. pg_trigger에서 stamp_record_check_in, stamp_record_review, stamp_record_export, stamp_record_diary가 모두 활성인지 확인합니다. [플래너 통합 점검](check-planner.sql)은 격리된 테스트 DB에서만 실행합니다.
3. 29일 계정으로 야간 인증 후 30일, 같은 날 후기 후 30일 유지, 수령 동시 요청에서 신규 1건, 해제 후 소유 유지, 90·120일 경계와 엽서 장착 거절을 확인합니다. 장애 시 FE 신규 동작을 끄고 기존 수집·선물 이력을 유지합니다.
4. 저장소 루트에서 python3 docs/api/stamp/verify.py로 OpenAPI 예시와 이미지 매핑을 검증합니다. 의존성은 scripts/test/requirements-contract.txt에 있습니다.

## 수결첩 #1009

|화면|API / 처리|영속 모델|검증 기준|
|---|---|---|---|
|W0~5 · M0~5 · D09 · 지도|stamps/eligibility, places/{placeId}/check-ins, me/stamp-book|stamp_check_ins, stamp_awards|후보 조회와 현장 판정 분리|
|W6~9 · M6~9|me/stamp-rewards, me/rewards/{code}/claim, me/stamp-rewards/equipment/{slot}|stamp_activity_days, stamp_reward_definitions, stamp_reward_claims, stamp_reward_equipment|30·90·120일, 수령과 적용 분리|
|소리마루 · 후기 · S25 · 일기|me/stamp-rewards/listening, 공개 후기 생성, 첫 플랜 저장, 일기 성공|stamp_listening, stamp_activity_days|한국 날짜당 1회, 플랜·일기는 #1008 선적용|

## 운영 전 회귀 점검

|시나리오|확인할 결과|자동 검증|
|---|---|---|
|29→30, 89→90, 119→120일|해당 선물만 새로 수령 가능해지고 이전 선물도 유지|JdbcStampStoreTests|
|동시 수령 20건, 해제 후 재수령|신규 수령 1건, 해제한 장식은 다시 적용되지 않음|JdbcStampStoreTests|
|표지 적용 후 프로필 해제 두 번|재조회 시 표지와 두 선물의 소유권 유지|JdbcStampStoreTests|
|타 계정의 표지 적용, 엽서 장착|각각 NOT_CLAIMED, SLOT_MISMATCH 반환|JdbcStampStoreTests|
|빈 본문, 누락된 code, 잘못된 타입, 같은 키에 다른 본문|400 또는 409. 기존 장착 상태 유지|StampWebBoundaryTests|
|자정 직전 완주 후 다음 날 종료 이벤트 재전송|추가 적립 없음. 새 재생 세션의 정상 완주만 적립|JdbcStampStoreTests|
|빈 플랜, 수정 버전, 일기 생성 중, 저장본 삭제|중복 적립 없음. 삭제 후에도 기존 적립 유지|check-planner.sql|
|장착 시 DB 외래 키 위반|같은 트랜잭션의 수령 기록까지 취소|check-planner.sql|

스테이징에서는 실제 웹·앱 두 기기로 같은 계정에 로그인하고 수령 직후 연결을 끊어 같은 키로 재시도합니다. 재조회 시 두 기기의 장착 상태와 일수가 일치하는지 확인합니다. 실기기 위치 권한 거절·복구, 해설 재생 중 백그라운드 전환도 별도로 확인합니다.
