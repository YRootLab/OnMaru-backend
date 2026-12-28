## 사진·분류·검색 결과가 없을 때 · v0.7.1

[05B 웹 전체 화면 · 클릭과 스크롤 규칙](../experience/web-05b.md)

[웹 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-162) · [모바일 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1725) · [아이콘 기준](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=133-586) · [직접 입력](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=346-2273) · [반경 확대 예시](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=348-2308)

|표시|코드|아이콘|검색 필터|직접 입력|
|---|---|---|---|---|
|한옥|HANOK|기와지붕|가능|가능|
|음식점|FOOD|따뜻한 그릇|가능|가능|
|카페|CAFE|찻잔|가능|가능|
|숙소|STAY|침대|가능|가능|
|관광지|SIGHT|산|미지원|가능|
|기타|OTHER|위치 핀|미지원|가능|

- ALL은 검색 전용이다. 검색 결과는 CatalogResult.category, 저장 후에는 Stop.catalogSnapshot.category 또는 Stop.kind, 직접 입력은 Custom.kind를 쓴다. 사진 URL 누락·null·불러오기 실패 시 같은 크기의 아이콘을 쓴다. 미등록 코드나 빈 유형은 화면에서 기타로 표시하며 이름으로 추정하거나 원본을 덮어쓰지 않는다. 목록에 유형을 글자로 함께 표시하고 장식용 아이콘은 스크린 리더에서 제외한다.
- 직접 입력에서 초기값은 OTHER다. 골목 비빔밥은 사용자가 FOOD를 선택한 예시다. addVisit.place.custom에 name, kind, point를 보내고 기존 직접 방문 수정에는 updateVisit.custom을 사용한다. point가 null이면 목록에만 표시하고 지도 핀이나 자동 이동 시간은 만들지 않는다. 직접 만든 한옥은 공식 한옥 목록으로 발행하지 않는다.
- FULL 또는 PARTIAL에 items가 비어 있으면 현재 조건의 검색 결과가 없다고 안내한다. 주변 500m에서 선택한 분류만 1km까지 넓힐 수 있다. page를 1로 되돌리고 다른 업종·기준 좌표·선택 날짜를 유지한다. 여전히 비면 지역 변경과 직접 입력을 제공한다. 검색어만 있는 경우 검색어 수정과 직접 입력을 제공한다.
- UNSUPPORTED는 해당 분류의 지역 자료가 준비되지 않았다는 안내와 지역 변경을 보여준다. 부분 지원 시 다른 탭은 유지한다. 429·5xx·시간 초과에는 기존 목록을 유지하고 재시도를 제공한다. 빈 결과와 오류는 구분한다. 늦게 도착한 이전 반경의 응답은 폐기한다.
- 이 변경은 경로 수를 늘리지 않는다. 이전 버전의 Custom.kind 검증기와 SQL CHECK는 HANOK을 거부하므로 DB, 서버, FE 순으로 호환 범위를 넓힌다. 직접 입력 6종의 추가와 재조회는 로컬 서버로 검사한다. 수정과 실시간 전파는 운영 구현 전이다.

## 전국 검색과 일정 저장 · 통합 v0.7 검토안

이 절이 기존 전북 시범 발행 가정보다 우선한다. [실측 보고서](../evidence/tour-gap.md) · [DBML](../../../../../database/modules/planner.dbml) · [Swagger](swagger.html)

|순서|/api/v1 이하|상태와 입력|
|---|---|---|
|1|GET /planner/places/coverage?regionCode=…|발행된 지역·분류와 기준일 조회. 지역 미지원과 검색 결과 없음 구분|
|2|POST /planner/places/catalog/search|page 1~3, query 또는 scope. REGION과 NEARBY 중 하나. 반환된 placeId와 catalogRevisionId를 한 쌍으로 보존|
|3|POST /map-rooms/{roomId}/trip-plans|기존 방에서 최초 한 번 생성. opId, title, startDate, endDate, timeZone. 201 PlanRef. 기존 일정이면 건너뜀|
|4|GET /trip-plans/{planId}|meta와 summary에서 실제 dayId·dayVersion을 선택한다. 화면상의 일차나 날짜 문자열로 수정하지 않는다|
|5|POST /trip-plans/{planId}/preview|아래 명령으로 시간·충돌 확인. 쓰기, 이벤트, 영수증 없음. 변경한 입력은 다시 검토|
|6|POST /trip-plans/{planId}/commands|동일 본문으로 확정. 200 data.createdStops에서 clientId에 대응하는 stopId를 찾는다|
|7|GET /trip-plans/{planId}?anchorDayId=…|변경 날짜의 확정 순서·시간·좌표를 다시 읽는다. 동행도 변경 이벤트 수신 후 같은 방식으로 복구한다|

운영안에서는 세션과 쓰기 CSRF, 방 멤버·편집 권한을 확인한다. 로컬 단독 검증 서버는 아래 실행 시 출력한 임시 roomId와 X-CSRF-TOKEN을 사용한다. 이 토큰은 GET 일정 조회에도 필요하다. 운영 인증을 대체하지 않는다.

~~~sh
python3 docs/planning/map-collab/planner-draft/national_plan.py out/semas/national.db out/semas/local-plan.db 18742
~~~

### 실제 카페 추가 요청과 영수증

검증 실행에서 캡처한 로컬 식별자이므로 다른 방에서는 검색과 일정 조회에서 받은 값으로 교체한다. 이동시간 null은 0분과 구별한다.

~~~json
{
  "opId": "250f65c0-2a2c-419e-91b9-3d3c160f3408",
  "baseRevision": 2,
  "expectedMetaVersion": 1,
  "expectedDayVersions": {
    "68cf0864-e0d1-4316-bc0a-3fef29110663": 2
  },
  "operations": [
    {
      "type": "addVisit",
      "clientId": "a33be6a8-c68b-4e32-96fa-fb5e4d842bad",
      "place": {
        "placeId": "p-semas-ma010120220806827821",
        "catalogRevisionId": "78bc4d8a-1112-57d3-ad43-d5b4b74703c3"
      },
      "toDayId": "68cf0864-e0d1-4316-bc0a-3fef29110663",
      "anchor": {
        "afterStopId": "0c62e81e-71d7-4532-8171-e1fe15025fe2",
        "beforeStopId": null
      },
      "incomingLeg": {
        "mode": "WALK",
        "travelMin": null
      },
      "outgoingLeg": null,
      "stayMin": 40,
      "fixedStartMin": null,
      "costKrw": null,
      "memo": null
    }
  ],
  "leaseProofs": []
}
~~~

~~~json
{
  "schemaVersion": "1.2",
  "data": {
    "opId": "250f65c0-2a2c-419e-91b9-3d3c160f3408",
    "planId": "076f068d-f39f-4217-b7c2-2d435b263dd5",
    "planRevision": 3,
    "changedDayIds": [
      "68cf0864-e0d1-4316-bc0a-3fef29110663"
    ],
    "createdStops": [
      {
        "clientId": "a33be6a8-c68b-4e32-96fa-fb5e4d842bad",
        "stopId": "aead8b4e-7e55-4b0c-a66b-8dff2d9f5bff"
      }
    ]
  }
}
~~~

### 데이터와 처리 순서

- 기존 catalog_place_sources의 공급자·데이터셋·외부 ID·언어로 식별한다. SEMAS 상가업소번호를 원천 키로 유지한다. 공개 placeId는 catalog_place_public_ids에서 발급한다. 로컬 p-semas 식별자와 날짜 기반 UUID를 운영에 복사하지 않는다.
- 현재 발행 포인터 catalog_active_datasets와 catalog_place_versions, planner_place_search, planner_region_coverage를 같은 발행 버전으로 조인한다. coverage는 지역과 분류별로 관리한다. 공개 ID의 내부 place_id까지 일치해야 한다. 검색어와 후보 목록은 방에 전파하지 않는다.
- 권한 확인 후 플랜 잠금 → 기존 영수증 확인 → 날짜·메타·삽입 위치 검증 → 활성 발행 포인터 공유 잠금과 출처별 저장 가능 여부 확인 → 시간 계산 → 방문·이동·메모·버전·trip_events 한 트랜잭션 → 커밋 후 전달. 재시도는 동일 사용자·opId·정규화 본문에만 기존 영수증을 반환한다. 발행 교체는 같은 포인터에 배타 잠금을 쓴다.
- trip_stops는 공개 장소와 직접 입력 중 하나만 가진다. 공개 장소이면 서버가 이름·좌표와 catalog_revision_id, catalog_provider, catalog_category, catalog_data_as_of를 함께 기록한다. 분류와 출처를 FE가 덮어쓸 수 없다. 버전 UUID는 정리될 수 있는 과거 발행본과 독립된 기록이다. 안정적인 공개 ID에 FK를 둔다. 직접 입력은 출처 필드를 모두 비운다. 기존 데이터가 있다면 증명 가능한 행만 이관하고 미해결 행을 분리한 후 제약을 활성화한다.
- Stop.catalogSnapshot은 당시 분류와 기준일을 제공한다. 현재 주소·지점은 재조회하며 발행 철회 또는 위치 변경 시 숨긴다. 일정과 지도는 같은 stopId를 키로 사용한다. 일정용 지도 번호는 날짜 내 position으로 파생한다. map_room_pins를 이중 생성하지 않는다. 타임아웃은 같은 opId로 재시도하고 성공 후 실행 취소는 새 removeVisit 명령이다.

|상태|FE 대응|
|---|---|
|400 INVALID_REQUEST|외부 ID·후보 전체·임의 좌표 입력을 거부한다|
|409 PLACE_CHANGED|발행 버전이 바뀌었다. 다시 검색해 위치 확인 후 새 명령을 만든다|
|409 VERSION_CONFLICT / ANCHOR_CHANGED|다른 편집자의 변경을 먼저 읽고 삽입 위치를 다시 정한다|
|409 OP_ID_REUSED|다른 본문에 동일 키 사용 금지. 자동 재시도 중단|
|422 CATALOG_VERSION_REQUIRED / PLACE_UNAVAILABLE|SEMAS 버전 누락 또는 미발행. 다시 검색하고 대체 장소를 고른다|
|422 TIME_CONFLICT|자정 초과나 고정 예약 충돌. 시간 수정 전 전체 롤백|

로컬 구현은 카탈로그 또는 직접 입력 방문을 1건씩 마지막에 추가하는 경로만 검증한다. 다른 명령은 PROBE_SCOPE로 거부한다. 운영 변경 전 실제 권한 철회, 동시 발행 전환, 다중 서버 이벤트 전달, 일정 중간 삽입과 실행 취소의 통합 시험이 필요하다.

## 장소 찾기와 카카오맵 열람 · v0.5

[웹·모바일 화면 체험](../place-search.html) · [검색 계약](swagger.html) · [통합 OpenAPI](planner-room.openapi.json)

### 무엇을 함께 볼 수 있는가

지민은 남부시장 다음에 식당을 찾는다. 일행에게 지점과 위치를 남겨야 한다면 온마루에서 저장 권한이 확인된 장소를 고른다. 혼자 주변 식당을 확인하고 싶을 때만 카카오맵 검색을 연다. 개인 약속은 처음부터 직접 입력할 수 있다. **카카오에서만 찾은 지점은 다시 열거나 동행과 공유할 수 없다.** 이 한계는 검색 전에 안내한다. 영업 중이거나 실제 방문했다는 인증 표시는 붙이지 않는다.

| 근거와 적용 범위 | 공식 안내 | 온마루 선택 |
|---|---|---|
| [카카오 운영정책 제5조 20·30호](https://developers.kakao.com/terms/ko/site-policies) | 캐시 목적·최신성, 복제·가공·제공 등 금지 행위를 규정한다 | 일반 캐시 조항을 Local 응답 보관 허가로 해석하지 않는다 |
| [여행 일정과 초대한 동행에 대한 답변 · 2026-11-11](https://devtalk.kakao.com/t/api/152683) | 한 곳을 선택해도 명칭·주소·좌표·분류를 저장해 재사용할 수 없다. 개인의 같은 이용 세션에서 화면 표시를 위한 일시 메모리는 가능하다 | 한 검색 화면의 표시 수명으로 더 짧게 제한한다. 5분 TTL, 주기적 갱신, 사용자별 Redis 키도 쓰지 않는다 |
| [장소 ID와 URL · 2026-10-15](https://devtalk.kakao.com/t/id-id-974184/152115) | 카카오맵 연결용 ID·URL 보관은 가능하다. ID로 상세를 다시 읽는 API는 없다 | 두 값 모두 보관하지 않는다. 상세 URL은 현재 화면에서 열기만 한다. 향후 연결 보관은 별도 결정이다 |
| [직접 입력의 경계 · 2026-12-09](https://devtalk.kakao.com/t/api/153354) | 미리 채운 이름을 확인·수정해도 저장할 수 없다. 빈칸에 옮겨 적도록 유도하는 것도 독립 입력으로 보기 어렵다 | 직접 입력은 검색 전부터 제공하는 별도 출발점이다. 결과를 이름·좌표·메모로 넘기거나 같은 곳을 핀으로 다시 찍도록 유도하지 않는다 |
| [기기 보관과 반올림 좌표](https://devtalk.kakao.com/t/api/151963) · [Local 개발 가이드](https://developers.kakao.com/docs/ko/local/dev-guide) | 기기 안의 반올림 좌표도 보관 허용 범위가 아니다. 검색 응답에는 상세 페이지 URL이 있다 | 브라우저 저장소와 서버 저장소를 동일하게 다룬다. 명칭과 주소만으로 기존 카탈로그를 자동 병합하지 않는다 |

확인일은 2026-12-27이다. 운영정책과 개별 문의 답변의 효력과 범위는 구분한다. 별도 계약은 전제하지 않는다. 화면 출처 표시, 외부 검색 분리, 저장 필드 축소는 온마루의 보수적인 선택이다. 카카오 응답과 독립적으로 취득한 정보도 출처별 재사용·공유·보관 권한을 확인한 뒤에만 허용한다.

### S02 · S26~30 · S45~47 화면과 상태 전환

| 진입 | 웹과 모바일에서 보이는 것 | 선택 및 복귀 |
|---|---|---|
| 온마루 | 웹 왼쪽 패널과 모바일 시트에서 지역·지점명·종류를 함께 읽는다. 지도는 현재 여행을 유지한다 | 확정 전 앞뒤 구간과 지각 여부를 본다. addVisit으로 확정하면 해당 날짜를 재조회한다. 같은 이름이라도 ID가 다르면 합치지 않는다 |
| 직접 입력 | 내 약속의 이름과 종류를 독립적으로 작성한다. 외부 데이터를 자동 완성하지 않는다 | point가 null이면 시간표에만 표시한다. 이동 시간은 미정이며 0분으로 계산하지 않는다. 독립적인 수동 위치 입력은 별도의 기존 기능이다 |
| 카카오맵 확인 | ‘검색 결과는 일정에 남거나 동행에게 공유되지 않아요’를 검색 전에 보여준다. 현재 여행 위치나 검색어를 자동 전송하지 않는다 | 명시한 검색 뒤 출처·지점명·주소·분류와 ‘지도 열기’만 표시한다. 새 탭은 noopener,noreferrer를 쓴다. 닫으면 원래 날짜·삽입 위치·스크롤로 복귀한다 |
| 빈 결과·장애·뒤로 가기 | 검색 중 이전 목록을 지운다. 0건이면 지역·지점명 변경, 429면 대기, 장애면 다시 시도와 온마루 탐색을 제시한다 | 다른 탭 선택, 닫기, pagehide, 로그아웃에 요청 중단·세대 증가·상태 제거. BFCache 복귀도 빈 화면이다. 초점은 원래 버튼으로 복원한다 |

시트의 상단 날짜와 하단 추가 버튼은 늘리지 않는다. 검색을 닫았을 때 동료가 기준 방문을 삭제했다면 삽입 위치를 다시 고른다. 온이 추천·소리 코스·온기·지도에서 온 후보도 동일한 저장 검사를 받는다. 카카오 결과를 뒤에서 온마루 장소에 매칭하거나 추천 점수·이동 시간·검색 인덱스·AI 입력에 넣지 않는다.

### 읽기 계약과 저장 경계

통합안은 35개 작업이다. 기존 방 10개, 일정 18개, 관리 제안 4개에 검색 2개와 지역별 지원 범위 조회 1개를 더했다. 두 검색은 로그인 세션과 CSRF 헤더를 사용하는 조회 전용 POST다. 쿼리가 주소창과 접근 로그에 노출될 위험을 낮춘다. 자체 변경이 없어 opId·임대·planRevision·Outbox를 만들지 않는다. 재호출은 외부 쿼터를 소모한다.

| 작업 | 입력과 응답 | 다음 단계 |
|---|---|---|
| POST /api/v1/planner/places/catalog/search | page와 query 또는 scope를 받아 ONMARU, coverage, items, hasMore를 반환한다. 저장 가능한 항목만 placeId를 가진다 | 이름과 주소를 서버가 다시 읽는다. previewPlan과 editPlan에서 접근 가능 여부와 출처를 모두 재검사한다 |
| POST /api/v1/planner/places/kakao/search | query와 page를 받아 KAKAO_LIVE, items, hasMore를 반환한다. 항목은 name, address, category, placeUrl만 포함한다 | 후보 ID, 전화번호, 좌표, planId가 없다. URL은 카카오 장소 도메인과 숫자 경로만 HTTPS로 열고 검증 실패 시 외부 이동을 막는다 |

두 경로 모두 공백 제거 후 1~80자, 페이지 1~3, 페이지당 10건이다. 3페이지 또는 공급자의 마지막 페이지면 hasMore=false다. 자동 입력 요청은 내부 검색에만 300ms 지연을 둔다. 카카오 검색은 명시적으로 제출할 때만 서버가 /v2/local/search/keyword.json을 호출한다. 서버 키는 브라우저에 주지 않는다. 제한은 사용자당 초당 2회, 총 대기 3초, 자동 재시도 0회로 제안한다. 외부 제공자의 제한과 별개다. 재시도는 사용자가 선택한다. 400은 입력 안내, 401은 재로그인, 403은 권한 확인, 429는 Retry-After만큼 대기, 503은 공급자 오류·형식 불일치, 504는 시간 초과다.

모든 검색 응답과 오류에 Cache-Control private, no-store를 사용한다. 카카오 응답은 요청별 처리 버퍼와 해당 사용자의 화면 메모리에만 둔다. CDN·서비스워커·영속 쿼리 캐시·Redis·공유 상태·검색 이력에서 제외한다. 외부 HTTP 클라이언트의 URL 쿼리, 요청·응답 본문, 예외 메시지, 세션 리플레이와 분석 이벤트도 수집하지 않는다. 사용량 제한에는 사용자별 카운터만 쓴다. 감독 지표는 출처별 건수·지연·오류율·잔여 쿼터와 저장 차단 건수다. 검색어나 지점명은 차원으로 쓰지 않는다.

### ERD · 기존 13개 테이블 유지

~~~mermaid
flowchart LR
  A[저장 권한이 있는 카탈로그] -->|공개 ID| S[trip_stops]
  B[직접 작성한 일정] --> C[trip_custom_places]
  C -->|같은 plan_id| S
  S --> E[일정 변경과 trip_events]
  K[카카오 Local] --> V[개인 화면 메모리]
  V --> M[카카오맵 열기]
  V --> X[탐색 종료 시 제거]
~~~

trip_stops의 place_public_id와 custom_place_id는 정확히 하나만 존재한다. trip_catalog_source_ck는 기존 온기의 p-ext- 식별자 유입을 거절한다. 이 제약 하나로 출처가 증명되지는 않는다. BE가 카탈로그의 승인된 출처를 확인하고 catalog_external_places에 연결된 ID와 별칭, 권리가 불명확한 항목을 제외한다. 새 출처 심사 기록이 없으면 허용하지 않는다. 입력 문자열의 실제 출처는 DB가 판별할 수 없어 UI·API·로그 검사를 병행한다. 카카오 후보 테이블이나 임시 저장소를 만들지 않는다.

catalog_name과 좌표 스냅샷, 사용자 메모, WebSocket, 보관 JSON, PDF, 일기까지 허용 목록으로 투영한다. 기존 온기 등록 경로는 CLIENT_ASSERTED로 이름·위치를 보관할 수 있어 플래너에서 호출하지 않는다. 운영 중 사용 여부와 별도 계약·과거 자료의 출처는 별도로 감사한다. 이번 변경은 온기 런타임이나 기존 데이터 삭제를 포함하지 않는다.

### 공동 인수 테스트

| 시나리오 | 기대 결과 |
|---|---|
| C28 · 서연의 외부 검색 뒤 지민이 재접속 | 지민에게 검색어·후보·지도 이동이 보이지 않는다. DB와 revision, 발행 건수는 불변이다 |
| C29 · 느린 응답 중 탭 전환 후 뒤로 가기 | 외부 목록이 되살아나지 않는다. 네트워크 캐시·브라우저 저장소·추적 로그에 합성 표식이 없다 |
| C30 · 외부 ID와 URL을 일정 입력에 주입 | PlaceInput은 p-ext-와 임의 필드를 거절한다. 출처 미승인 카탈로그는 서비스에서 차단한다. 날짜와 이벤트는 변하지 않는다 |
| C31 · 직접 약속과 온마루 장소를 보관 | 약속은 위치 미정, 승인된 장소만 핀으로 표시한다. 동행·재열기·PDF·일기에도 같은 구분을 유지한다 |
| C32 · 공급자 지연과 호출 제한 | 쿼터 소진 시 외부 검색만 멈추고 기존 원본, 직접 입력과 내부 탐색을 유지한다. 외부 오류 원문을 그대로 보내지 않는다 |

체험 화면은 합성 데이터와 메모리 전환을 이용한 설계 예시다. 실서비스 네트워크, 관측 도구의 본문 차단, 동행 권한, 실제 출처 심사와 보관본 검사는 구현 후 위 조건으로 검증한다.

## 공동 편집의 일관성 경계

방 한 개에 공동 원본을 최대 하나 둔다. 같은 방의 여러 날짜가 같은 변경에 묶이고, 날짜 선택과 지도 중심은 각자 유지한다. 접속자가 0명이면 소켓 자원만 정리한다. 72시간은 PLANNER 초대에 적용한다. 기존 MAP 방 수명은 유지한다. 이 문서의 정책은 #1003 검토안이며 현재 서버의 동작은 부록의 기존 구현 구분을 따른다.

### 쓰기와 알림 사이에서 장애가 난다면

1. FE는 확정 스냅샷과 대기 명령을 분리한다. 같은 날짜를 공유하는 쓰기는 순서대로 전송한다. 서버가 성공했다고 확인하기 전까지 미확정임을 표시한다. 사용자가 뜻을 바꾸면 새 opId를 쓴다.
2. Spring이 로그인과 방 권한을 확인하고 방 → 플랜 → 정렬된 날짜 순서로 잠근다. 권한 재검사 후 같은 opId의 작성자와 명령 지문이 맞으면 먼저 영수증을 돌려준다. 그 뒤에 새 명령의 버전과 임대를 검사한다. 네트워크 경로 조회는 잠금 밖에서 수행하고 잠금 안에서 입력 버전을 다시 비교한다.
3. 두 날짜의 방문, 구간, 각 dayVersion, 전체 revision과 trip_events 한 행을 한 트랜잭션에 기록한다. 날짜 변경은 trip_service_date_uk를 DEFERRED로 전환하고 trip_plans의 기간과 모든 대상 날짜를 함께 바꾼 뒤 IMMEDIATE로 검사한다. 일자 연속성과 전체 개수, 구간의 실제 인접성은 서비스도 검사한다.
4. trip_events가 변경 이력·영수증·Transactional Outbox 역할을 함께 맡는다. 발행 전 종료하면 미발행 행을 다시 읽는다. 발행 후 기록 전에 죽으면 같은 알림이 반복된다. 수신자는 planId와 revision으로 중복을 버린다. 재시도는 지수 지연과 지터를 적용하고 5회 실패 시 운영자에게 알린다. 실패한 선두 이벤트를 건너뛰지 않는다.
5. 단일 서버는 로컬 소켓 큐로 시작한다. 두 서버에서 A의 쓰기가 B에 연결한 사용자에게 전달되지 않는 실험을 기준으로 Redis Pub/Sub을 도입한다. 채널은 planner.{planId}, 메시지는 변경 식별자와 영향 날짜만 포함한다. 발행 작업자는 플랜 단위로 하나만 활성화하고 DB 잠금으로 선두를 선점한다. 여러 작업자가 단순히 행 단위 SKIP LOCKED를 쓰면 같은 플랜의 다음 행이 먼저 발행될 수 있다. 초기에는 단일 발행 프로세스를 유지한다.
6. Redis 접속 표시 키는 roomId와 sessionId로 구분하고 25초마다 갱신해 75초에 만료시키는 안이다. 커서는 최신 좌표만 전파하고 저장하지 않는다. 구독 노드마다 멤버십을 확인한다. Redis가 끊기면 타인 접속 표시는 미확인으로 바꾸고 각 노드가 DB 기준 PLAN_HEAD를 보내도록 한다. 메시지 유실은 changes와 주간 재조회로 복구한다. Redis에 쓰기 권한이나 임대의 최종 판단을 맡기지 않는다.

### FE와 BE가 병렬 개발 전 확인할 경계

| 상황 | FE 처리 | BE 보장과 남은 결정 |
|---|---|---|
| 방 생성·재입장 | 기존 방 생성 후 플랜 생성 시 PLANNER로 전환하고 READY 전에는 쓰기 잠금 | 기존 MAP의 만료 필수 규약과 PLANNER의 만료 null을 분리한다. 기존 방 생성과 WELCOME 확장 계약 병합을 먼저 검토한다 |
| 다른 날짜로 이동 | 장소와 메모를 함께 보여주고 취소할 때 이전 위치를 복원 | 출발·도착 날짜를 함께 검사한다. 이미 뒤이어 바뀌었으면 실행 취소도 새 명령으로 검증한다 |
| 기간 단축 | 잘릴 날짜와 방문 수를 먼저 보여준다 | 데이터가 남은 날의 무단 삭제 금지. 이동 또는 명시적 삭제 후 재시도한다 |
| 권한 회수·탈퇴 | 소켓 종료, 대기 전송 중지, 개인 사본만 다시 조회 | 추가 제안은 방장만 멤버 제거, 본인 탈퇴 허용, 방장 탈퇴 전 소유권 이관 필수다. 해당 관리 API와 영구 삭제 보존 기한은 승인 전 노출을 막는다 |
| 경로 제공자 장애 | 예상값과 미확정 표시를 구분한다 | 값이 없는 구간을 0분으로 판정하지 않는다. 모의 시간과 실제 연동을 분리한다 |
| 개인정보 | 커서와 채팅을 분리하고 보관 직전 포함 항목을 확인한다 | 개인 일기와 대화를 방에 발행하지 않는다. 로그아웃 시 캐시를 비운다 |

### 구축 순서

[Swagger UI](swagger.html)에서 신규 제안과 기존 계약을 전환한다. 신규 18개 작업은 목업 범위다. OpenAPI에서 FE 타입과 Spring 요청 검증을 생성하고 같은 C23 예제로 양쪽을 검사한다. 기존 계약 배포와 데이터 이전은 별도 승인 대상이다. PostgreSQL 검증은 격리된 스키마에서 V058의 방 구조와 회원·장소 대역을 사용했다. 전체 운영 마이그레이션 검증은 남아 있다.

기존 방은 MAP으로 유지한다. 확장 열과 제약을 먼저 배포하고 MAP 회귀 및 구버전 소켓 호환을 검사한 뒤 플래너 입장을 연다. 롤백은 새 쓰기와 방 생성을 먼저 닫고 기존 데이터와 이벤트는 보존한다. 만료일이 없는 방이 남아 있는 동안 예전 NOT NULL 제약을 복구하지 않는다.

### v0.5 플래너 협상안

[통합 OpenAPI](planner-room.openapi.json)와 [통합 WS](planner-room.ws.schema.json)는 기존 방 10개와 일정 18개를 연결하고 관리 작업 4개를 제안한다. 기존 계약 파일은 유지한다. v0.3의 작업 개수는 일정 전용이다. 기존 방 엔드포인트는 X-Onmaru-Planner 헤더 값 1, 소켓은 planner=1로 협상한다. 초대 만료는 필수이고 방 만료만 nullable이다. 브라우저에서는 소켓에 사용자 지정 헤더를 요구하지 않는다.

방 관리 제안은 방 행을 먼저 잠근 뒤 ACTIVE와 현재 역할을 확인한다. leavePlannerRoom은 일반 멤버 본인, removePlannerMember는 방장이 다른 멤버에게만 사용한다. 두 경우 대상 임대와 세션을 정리하고 멤버십을 제거한다. 재입장을 막으려면 기존 활성 초대를 모두 철회하고 나머지 참여자에게 새 링크 발급을 안내한다. transferPlannerOwner는 기존 방장을 MEMBER로, 대상 멤버를 OWNER로 함께 바꾼다. created_by는 생성 기록으로 보존한다. closePlannerRoom은 공동 원본을 닫고 세션과 초대를 해제한다. 영구 삭제는 별도 정책이다.

성공은 204다. 커밋 뒤 각 서버가 대상 세션을 닫고 참여자 목록을 갱신한다. 제거와 이동을 동시에 실행해 제거가 먼저 확정되면 후속 이동과 변경 이력 조회를 거절해야 한다. 관리 요청에는 일정 영수증이 없으므로 결과가 불명확하면 내 방 목록과 방 상세부터 확인한다. 방장 이관, 초대 일괄 철회, 보존 기간과 모든 서버에서의 권한 회수 방식이 승인되기 전에는 관리 기능을 숨긴다.

### 일정 전용 18개 작업

| 작업 | 메서드 | 경로 | 용도 |
| --- | --- | --- | --- |
| createPlan | POST | /map-rooms/{roomId}/trip-plans | 방의 초안 생성 |
| findRoomPlan | GET | /map-rooms/{roomId}/trip-plans | 방에서 초안 찾기 |
| readPlan | GET | /trip-plans/{planId} | 일자 요약과 주간 상세 |
| editPlan | POST | /trip-plans/{planId}/commands | 공동 초안 원자 편집 |
| listChanges | GET | /trip-plans/{planId}/changes | 누락된 변경 이력 |
| listLeases | GET | /trip-plans/{planId}/leases | 임대 현황 |
| acquireLease | POST | /trip-plans/{planId}/stops/{stopId}/lease | 선점 |
| renewLease | PUT | /trip-plans/{planId}/stops/{stopId}/lease | 연장 |
| releaseLease | DELETE | /trip-plans/{planId}/stops/{stopId}/lease | 반환 |
| saveMemo | PUT | /trip-plans/{planId}/stops/{stopId}/memo | 팀 메모 변경 |
| reviewPlan | GET | /trip-plans/{planId}/review | 검토와 PDF용 전체 여행 |
| saveExport | POST | /map-rooms/{roomId}/trip-plan-exports | 개인 보관본 확정 |
| listExports | GET | /me/trip-plan-exports | 내 플랜 목록 |
| getExport | GET | /me/trip-plan-exports/{exportId} | 내 플랜 상세 |
| requestDiary | POST | /me/trip-plan-exports/{exportId}/diaries | 후속 일기 생성 |
| getDiary | GET | /me/diary-jobs/{jobId} | 후속 일기 작업 조회 |
| previewPlan | POST | /trip-plans/{planId}/preview | 방문 및 이동 변경 후 시간과 합계 미리보기 |
| listMyPlans | GET | /me/trip-plans | 참여 중인 편집 가능한 플랜 조회 |


### PostgreSQL 데이터 사전

신규 테이블 간 선은 내부 외래 키를 나타낸다. 기존 회원·방·세션·장소를 참조하는 외래 키와 복합 키의 구성 열은 아래 제약식이 기준이다.

#### trip_plans · 여행 원본

```sql
CHECK ((((end_date - start_date) >= 0) AND ((end_date - start_date) <= 59)))
CHECK ((meta_version > 0))
CHECK (((cardinality(palette) = 7) AND (array_ndims(palette) = 1) AND (array_position(palette, NULL::text) IS NULL) AND (palette <@ ARRAY['TANGERINE'::text, 'INDIGO'::text, 'JADE'::text, 'PLUM'::text, 'OCHRE'::text, 'ROSE'::text, 'SEA'::text])))
PRIMARY KEY (id)
CHECK ((revision > 0))
UNIQUE (room_id)
FOREIGN KEY (room_id, room_kind) REFERENCES map_rooms(id, room_kind) ON DELETE CASCADE
CHECK ((time_zone = 'Asia/Seoul'::text))
CHECK ((btrim(title) <> ''::text))
```

#### trip_days · 여행 날짜

```sql
CHECK ((day_version > 0))
PRIMARY KEY (id)
FOREIGN KEY (plan_id) REFERENCES trip_plans(id) ON DELETE CASCADE
UNIQUE (plan_id, id)
UNIQUE (plan_id, service_date) DEFERRABLE
```

#### trip_custom_places · 직접 만든 장소

```sql
CHECK (((lat IS NULL) = (lng IS NULL)))
CHECK ((((lat >= ('-90'::integer)::numeric) AND (lat <= (90)::numeric)) AND ((lng >= ('-180'::integer)::numeric) AND (lng <= (180)::numeric))))
CHECK ((kind = ANY (ARRAY['HANOK'::text, 'CAFE'::text, 'STAY'::text, 'SIGHT'::text, 'OTHER'::text])))
CHECK ((btrim((name)::text) <> ''::text))
PRIMARY KEY (id)
FOREIGN KEY (plan_id) REFERENCES trip_plans(id) ON DELETE CASCADE
UNIQUE (plan_id, id)
```

#### trip_stops · 방문과 순서

trip_snapshot_ck는 공개 방문에 발행 UUID·출처·분류·기준일을 요구한다. 직접 입력에는 네 값을 모두 비운다.

```sql
CHECK (((place_public_id)::text !~~ 'p-ext-%'::text))
CHECK ((num_nonnulls(place_public_id, custom_place_id) = 1))
CHECK ((((place_public_id IS NOT NULL) AND (catalog_name IS NOT NULL) AND (btrim(catalog_name) <> ''::text) AND (catalog_lat IS NOT NULL) AND (catalog_lng IS NOT NULL)) OR ((place_public_id IS NULL) AND (num_nonnulls(catalog_name, catalog_lat, catalog_lng) = 0))))
CHECK ((((catalog_lat >= ('-90'::integer)::numeric) AND (catalog_lat <= (90)::numeric)) AND ((catalog_lng >= ('-180'::integer)::numeric) AND (catalog_lng <= (180)::numeric))))
CHECK (((cost_krw >= 0) AND (cost_krw <= 999999999)))
UNIQUE (day_id, id)
UNIQUE (day_id, "position") DEFERRABLE INITIALLY DEFERRED
CHECK (((fixed_start_min >= 0) AND (fixed_start_min <= 1439)))
PRIMARY KEY (id)
FOREIGN KEY (place_public_id) REFERENCES catalog_place_public_ids(public_id)
FOREIGN KEY (plan_id, custom_place_id) REFERENCES trip_custom_places(plan_id, id) DEFERRABLE INITIALLY DEFERRED
FOREIGN KEY (plan_id, day_id) REFERENCES trip_days(plan_id, id) ON DELETE CASCADE
CHECK (("position" > 0))
CHECK (((stay_min >= 1) AND (stay_min <= 1440)))
CHECK ((stop_version > 0))
CREATE INDEX trip_stops_catalog_idx ON onmaru.trip_stops USING btree (place_public_id) WHERE (place_public_id IS NOT NULL)
CREATE INDEX trip_stops_custom_idx ON onmaru.trip_stops USING btree (plan_id, custom_place_id) WHERE (custom_place_id IS NOT NULL)
```

#### trip_legs · 이동 구간

```sql
CHECK ((from_stop_id <> to_stop_id))
FOREIGN KEY (day_id, from_stop_id) REFERENCES trip_stops(day_id, id) ON DELETE CASCADE
FOREIGN KEY (day_id, to_stop_id) REFERENCES trip_stops(day_id, id) ON DELETE CASCADE
CHECK ((mode = ANY (ARRAY['WALK'::text, 'CAR'::text, 'TRANSIT'::text, 'BUS'::text, 'SUBWAY'::text])))
PRIMARY KEY (from_stop_id)
UNIQUE (to_stop_id)
CHECK (((travel_min >= 0) AND (travel_min <= 1440)))
CREATE INDEX trip_legs_day_idx ON onmaru.trip_legs USING btree (day_id)
```

#### trip_memos · 공유 메모

```sql
CHECK (((body IS NULL) OR (btrim((body)::text) <> ''::text)))
CHECK ((memo_version > 0))
PRIMARY KEY (stop_id)
FOREIGN KEY (stop_id) REFERENCES trip_stops(id) ON DELETE CASCADE
```

#### trip_leases · 편집 임대

```sql
FOREIGN KEY (holder_id) REFERENCES identity_members(id) ON DELETE CASCADE
UNIQUE (lease_id)
PRIMARY KEY (stop_id)
FOREIGN KEY (session_id) REFERENCES map_room_sessions(id) ON DELETE CASCADE
FOREIGN KEY (stop_id) REFERENCES trip_stops(id) ON DELETE CASCADE
CREATE INDEX trip_leases_session_idx ON onmaru.trip_leases USING btree (session_id)
CREATE INDEX trip_leases_expiry_idx ON onmaru.trip_leases USING btree (expires_at)
```

#### trip_events · 변경 이력과 아웃박스

```sql
FOREIGN KEY (actor_id) REFERENCES identity_members(id) ON DELETE SET NULL
CHECK ((attempts >= 0))
CHECK ((kind = ANY (ARRAY['create'::text, 'edit'::text, 'memo'::text])))
PRIMARY KEY (plan_id, revision)
FOREIGN KEY (plan_id) REFERENCES trip_plans(id) ON DELETE CASCADE
UNIQUE (plan_id, op_id)
CHECK ((jsonb_typeof(receipt) = 'object'::text))
CHECK ((revision > 0))
CREATE INDEX trip_pending_idx ON onmaru.trip_events USING btree (next_attempt_at, plan_id, revision) WHERE (published_at IS NULL)
```

#### trip_exports · 개인 보관함

```sql
FOREIGN KEY (id, current_version) REFERENCES trip_export_versions(export_id, version) DEFERRABLE INITIALLY DEFERRED
CHECK ((current_version > 0))
FOREIGN KEY (owner_id) REFERENCES identity_members(id) ON DELETE CASCADE
UNIQUE (owner_id, id)
UNIQUE (owner_id, source_plan_id)
PRIMARY KEY (id)
CREATE INDEX trip_exports_list_idx ON onmaru.trip_exports USING btree (owner_id, updated_at DESC, id DESC)
```

#### trip_export_versions · 보관 버전

```sql
FOREIGN KEY (export_id) REFERENCES trip_exports(id) ON DELETE CASCADE
UNIQUE (export_id, source_revision)
PRIMARY KEY (export_id, version)
CHECK ((schema_version > 0))
CHECK ((jsonb_typeof(snapshot) = 'object'::text))
CHECK ((source_revision > 0))
CHECK ((version > 0))
```

#### trip_export_receipts · 저장 영수증

```sql
FOREIGN KEY (export_id, version) REFERENCES trip_export_versions(export_id, version) ON DELETE CASCADE
FOREIGN KEY (owner_id, export_id) REFERENCES trip_exports(owner_id, id) ON DELETE CASCADE
PRIMARY KEY (owner_id, op_id)
```

#### diary_months · 일기 월 한도

```sql
CHECK (((used + reserved) <= 3))
CHECK ((EXTRACT(day FROM month_kst) = (1)::numeric))
FOREIGN KEY (owner_id) REFERENCES identity_members(id) ON DELETE CASCADE
PRIMARY KEY (owner_id, month_kst)
CHECK (((reserved >= 0) AND (reserved <= 3)))
CHECK (((used >= 0) AND (used <= 3)))
```

#### diary_jobs · 일기 작업

```sql
CHECK (((state = 'SUCCEEDED'::text) = (result IS NOT NULL)))
FOREIGN KEY (export_id, version) REFERENCES trip_export_versions(export_id, version) ON DELETE CASCADE
CHECK ((generation > 0))
FOREIGN KEY (owner_id, export_id) REFERENCES trip_exports(owner_id, id) ON DELETE CASCADE
FOREIGN KEY (owner_id, month_kst) REFERENCES diary_months(owner_id, month_kst) ON DELETE CASCADE
UNIQUE (owner_id, op_id)
PRIMARY KEY (id)
CHECK (((result IS NULL) OR ((jsonb_typeof(result) = 'array'::text) AND (jsonb_array_length(result) = 4))))
CHECK ((state = ANY (ARRAY['QUEUED'::text, 'RUNNING'::text, 'SUCCEEDED'::text, 'FAILED'::text, 'EXPIRED'::text])))
CREATE INDEX diary_pending_idx ON onmaru.diary_jobs USING btree (expires_at) WHERE (state = ANY (ARRAY['QUEUED'::text, 'RUNNING'::text]))
```

### 적용 검토용 DDL

```sql
-- #1003 검토용 PostgreSQL 17. V020, V058 이후의 격리 DB에서만 검증한다.
-- Flyway 입력이 아니다. 검토용 map_rooms 확장 포함. cross-row 규칙은 BE 문서의 트랜잭션 표 참조.
BEGIN;
SET LOCAL search_path = onmaru, pg_catalog;

-- 기존 방은 MAP으로 유지한다. 플랜 생성과 같은 트랜잭션에서만 PLANNER로 전환한다.
ALTER TABLE map_rooms
  ADD COLUMN room_kind text NOT NULL DEFAULT 'MAP',
  ALTER COLUMN expires_at DROP NOT NULL,
  ADD CONSTRAINT map_room_lifetime_ck CHECK (
    (room_kind='MAP' AND expires_at IS NOT NULL)
    OR (room_kind='PLANNER' AND expires_at IS NULL)
  ),
  ADD CONSTRAINT map_room_kind_uk UNIQUE(id,room_kind);

CREATE TABLE trip_plans (
  id uuid PRIMARY KEY,
  room_id uuid NOT NULL UNIQUE,
  room_kind text GENERATED ALWAYS AS ('PLANNER'::text) STORED,
  FOREIGN KEY(room_id,room_kind) REFERENCES map_rooms(id,room_kind) ON DELETE CASCADE,
  title text NOT NULL CHECK (btrim(title) <> ''),
  start_date date NOT NULL, end_date date NOT NULL,
  time_zone text NOT NULL DEFAULT 'Asia/Seoul' CHECK (time_zone = 'Asia/Seoul'),
  palette text[] NOT NULL DEFAULT ARRAY['TANGERINE','INDIGO','JADE','PLUM','OCHRE','ROSE','SEA'],
  revision bigint NOT NULL DEFAULT 1 CHECK (revision > 0),
  meta_version bigint NOT NULL DEFAULT 1 CHECK (meta_version > 0),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (end_date - start_date BETWEEN 0 AND 59),
  CHECK (cardinality(palette)=7 AND array_ndims(palette)=1 AND array_position(palette,NULL) IS NULL
         AND palette <@ ARRAY['TANGERINE','INDIGO','JADE','PLUM','OCHRE','ROSE','SEA'])
);

CREATE TABLE trip_days (
  id uuid PRIMARY KEY,
  plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  service_date date NOT NULL,
  day_version bigint NOT NULL DEFAULT 1 CHECK (day_version > 0),
  UNIQUE(plan_id,id), CONSTRAINT trip_service_date_uk UNIQUE(plan_id,service_date) DEFERRABLE INITIALLY IMMEDIATE
);

CREATE TABLE trip_custom_places (
  id uuid PRIMARY KEY, plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  name varchar(80) NOT NULL CHECK (btrim(name) <> ''),
  kind text NOT NULL CHECK(kind IN ('HANOK','FOOD','CAFE','STAY','SIGHT','OTHER')),
  lat numeric(9,6), lng numeric(9,6),
  CHECK ((lat IS NULL) = (lng IS NULL)),
  CHECK (lat BETWEEN -90 AND 90 AND lng BETWEEN -180 AND 180),
  UNIQUE(plan_id,id)
);

CREATE TABLE trip_stops (
  id uuid PRIMARY KEY, plan_id uuid NOT NULL, day_id uuid NOT NULL,
  position integer NOT NULL CHECK(position > 0),
  place_public_id varchar REFERENCES catalog_place_public_ids(public_id),
  custom_place_id uuid,
  catalog_revision_id uuid, catalog_provider text, catalog_category text, catalog_data_as_of date,
  CONSTRAINT trip_snapshot_ck CHECK (
    (place_public_id IS NULL AND num_nonnulls(catalog_revision_id,catalog_provider,catalog_category,catalog_data_as_of)=0)
    OR (place_public_id IS NOT NULL AND catalog_revision_id IS NOT NULL AND catalog_data_as_of IS NOT NULL
        AND NULLIF(btrim(catalog_provider),'') IS NOT NULL AND NULLIF(btrim(catalog_category),'') IS NOT NULL)),
  catalog_name text, catalog_lat numeric(9,6), catalog_lng numeric(9,6),
  stay_min integer NOT NULL CHECK(stay_min BETWEEN 1 AND 1440),
  fixed_start_min integer CHECK(fixed_start_min BETWEEN 0 AND 1439),
  cost_krw bigint CHECK(cost_krw BETWEEN 0 AND 999999999),
  stop_version bigint NOT NULL DEFAULT 1 CHECK(stop_version > 0),
  FOREIGN KEY(plan_id,day_id) REFERENCES trip_days(plan_id,id) ON DELETE CASCADE,
  FOREIGN KEY(plan_id,custom_place_id) REFERENCES trip_custom_places(plan_id,id) DEFERRABLE INITIALLY DEFERRED,
  -- 등록된 외부 온기 장소도 일정에 직접 연결하지 않는다. 다른 출처의 사용권은 서비스에서 확인한다.
  CONSTRAINT trip_catalog_source_ck CHECK (place_public_id NOT LIKE 'p-ext-%'),
  CHECK (num_nonnulls(place_public_id,custom_place_id)=1),
  CHECK ((place_public_id IS NOT NULL AND catalog_name IS NOT NULL AND btrim(catalog_name)<>''
          AND catalog_lat IS NOT NULL AND catalog_lng IS NOT NULL)
      OR (place_public_id IS NULL AND num_nonnulls(catalog_name,catalog_lat,catalog_lng)=0)),
  CHECK(catalog_lat BETWEEN -90 AND 90 AND catalog_lng BETWEEN -180 AND 180),
  UNIQUE(day_id,id), UNIQUE(day_id,position) DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX trip_stops_catalog_idx ON trip_stops(place_public_id) WHERE place_public_id IS NOT NULL;
CREATE INDEX trip_stops_custom_idx ON trip_stops(plan_id,custom_place_id) WHERE custom_place_id IS NOT NULL;

CREATE TABLE trip_legs (
  day_id uuid NOT NULL,
  from_stop_id uuid PRIMARY KEY, to_stop_id uuid NOT NULL UNIQUE,
  mode text NOT NULL CHECK(mode IN ('WALK','CAR','TRANSIT','BUS','SUBWAY')),
  travel_min integer CHECK(travel_min BETWEEN 0 AND 1440),
  CHECK(from_stop_id <> to_stop_id),
  FOREIGN KEY(day_id,from_stop_id) REFERENCES trip_stops(day_id,id) ON DELETE CASCADE,
  FOREIGN KEY(day_id,to_stop_id) REFERENCES trip_stops(day_id,id) ON DELETE CASCADE
);
CREATE INDEX trip_legs_day_idx ON trip_legs(day_id);

CREATE TABLE trip_memos (
  stop_id uuid PRIMARY KEY REFERENCES trip_stops(id) ON DELETE CASCADE,
  body varchar(240) CHECK(body IS NULL OR btrim(body)<>''),
  memo_version bigint NOT NULL CHECK(memo_version > 0)
);
CREATE TABLE trip_leases (
  stop_id uuid PRIMARY KEY REFERENCES trip_stops(id) ON DELETE CASCADE,
  holder_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  session_id uuid NOT NULL REFERENCES map_room_sessions(id) ON DELETE CASCADE,
  lease_id uuid NOT NULL UNIQUE, expires_at timestamptz NOT NULL
);
CREATE INDEX trip_leases_session_idx ON trip_leases(session_id);
CREATE INDEX trip_leases_expiry_idx ON trip_leases(expires_at);

-- 같은 확인 요청을 중복 적용하지 않도록 영수증과 변경 이력/발행 큐를 한 행에 기록한다.
CREATE TABLE trip_events (
  plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  revision bigint NOT NULL CHECK(revision > 0),
  op_id uuid NOT NULL, actor_id uuid REFERENCES identity_members(id) ON DELETE SET NULL,
  kind text NOT NULL CHECK (kind IN ('create','edit','memo')),
  request_fingerprint bytea NOT NULL,
  receipt jsonb NOT NULL CHECK(jsonb_typeof(receipt)='object'),
  changed_day_ids uuid[] NOT NULL,
  meta_changed boolean NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
  published_at timestamptz, attempts integer NOT NULL DEFAULT 0 CHECK(attempts >= 0),
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(plan_id,revision), UNIQUE(plan_id,op_id)
);
CREATE INDEX trip_pending_idx ON trip_events(next_attempt_at,plan_id,revision) WHERE published_at IS NULL;

CREATE TABLE trip_exports (
  id uuid PRIMARY KEY, owner_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  source_plan_id uuid NOT NULL, current_version bigint NOT NULL CHECK(current_version>0),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(owner_id,source_plan_id), UNIQUE(owner_id,id)
);
CREATE INDEX trip_exports_list_idx ON trip_exports(owner_id,updated_at DESC,id DESC);
CREATE TABLE trip_export_versions (
  export_id uuid NOT NULL REFERENCES trip_exports(id) ON DELETE CASCADE,
  version bigint NOT NULL CHECK(version>0), source_revision bigint NOT NULL CHECK(source_revision>0),
  schema_version integer NOT NULL CHECK(schema_version>0),
  snapshot jsonb NOT NULL CHECK(jsonb_typeof(snapshot)='object'),
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(export_id,version), UNIQUE(export_id,source_revision)
);
ALTER TABLE trip_exports ADD CONSTRAINT trip_current_fk FOREIGN KEY(id,current_version)
  REFERENCES trip_export_versions(export_id,version) DEFERRABLE INITIALLY DEFERRED;
CREATE TABLE trip_export_receipts (
  owner_id uuid NOT NULL, op_id uuid NOT NULL, request_fingerprint bytea NOT NULL,
  export_id uuid NOT NULL, version bigint NOT NULL,
  PRIMARY KEY(owner_id,op_id),
  FOREIGN KEY(owner_id,export_id) REFERENCES trip_exports(owner_id,id) ON DELETE CASCADE,
  FOREIGN KEY(export_id,version) REFERENCES trip_export_versions(export_id,version) ON DELETE CASCADE
);

-- 후속 일기. 기존 journey 크레딧과 독립된 월 3회 정책을 채택할 때만 사용한다.
CREATE TABLE diary_months (
  owner_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  month_kst date NOT NULL CHECK(extract(day FROM month_kst)=1),
  reserved integer NOT NULL DEFAULT 0 CHECK(reserved BETWEEN 0 AND 3),
  used integer NOT NULL DEFAULT 0 CHECK(used BETWEEN 0 AND 3),
  CHECK(used+reserved<=3), PRIMARY KEY(owner_id,month_kst)
);
CREATE TABLE diary_jobs (
  id uuid PRIMARY KEY, owner_id uuid NOT NULL, month_kst date NOT NULL,
  op_id uuid NOT NULL, request_fingerprint bytea NOT NULL, export_id uuid NOT NULL, version bigint NOT NULL,
  state text NOT NULL CHECK(state IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','EXPIRED')),
  generation integer NOT NULL DEFAULT 1 CHECK(generation>0), expires_at timestamptz NOT NULL,
  result jsonb, created_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((state='SUCCEEDED')=(result IS NOT NULL)),
  CHECK (result IS NULL OR (jsonb_typeof(result)='array' AND jsonb_array_length(result)=4)),
  UNIQUE(owner_id,op_id),
  FOREIGN KEY(owner_id,month_kst) REFERENCES diary_months(owner_id,month_kst) ON DELETE CASCADE,
  FOREIGN KEY(owner_id,export_id) REFERENCES trip_exports(owner_id,id) ON DELETE CASCADE,
  FOREIGN KEY(export_id,version) REFERENCES trip_export_versions(export_id,version) ON DELETE CASCADE
);
CREATE INDEX diary_pending_idx ON diary_jobs(expires_at) WHERE state IN ('QUEUED','RUNNING');
COMMIT;

```

## 지역과 반경으로 장소 찾기 · v0.6 검토안

플래너의 장소 추가에서 검색한다. 여행 날짜와 검색 지역은 독립적이다. 전주 한옥마을에서 출발해 한국집을 찾는 예시다. 전주만 상가정보를 발행했다고 가정했다. 익산 화면은 가상 미지원 사례다. 그림의 상호와 기준일은 전북 표본에서 왔다. 실제 운영 발행 여부는 coverage로 확인한다.

| 화면 | 웹 | 모바일 | 검수 기준 |
|---|---|---|---|
| S02 첫날 | [웹 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1697) | [모바일 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1705) | 지역 변경 → 전주시 전체 적용 → 한국집 → 1일차에 담기. 13시 10분 시작 |
| S28 둘째 날 | [웹 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1713) | [모바일 검색](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1721) | 지도 중심은 같은 한옥마을, 이전 방문은 남부시장. 11시 시작. 검색 중심 변경이 날짜나 이전 방문을 바꾸지 않는다 |
| 복구 예시 | [웹](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1729) | [모바일](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=318-1736) | 반경 내 없음, 지역 미지원, 지연, 기준 위치 없음. 검색어와 일차를 유지하고 재시도하거나 직접 입력 |

### 호출 순서와 화면 표시

모든 경로 앞에 /api/v1을 붙인다. Swagger의 r2-map-audio-insights에서 기존 두 조회를 보고 통합 v0.6에서 제안 경로를 확인한다.

1. 시·도 목록은 GET /visit-review-regions, 하위 지역은 같은 경로에 parentRegionCode를 전달한다. 응답의 이름과 공개 코드만 이용한다. 리뷰 수로 지원 여부를 추정하지 않는다. 지도에서 직접 고른 중심은 GET /regions/resolve?lat=35.81827&lng=127.15361 로 표시 이름을 확인한다. 후보가 없거나 경계가 모호하면 직접 지역을 선택한다. 코드 문자열을 자르거나 법정동 번호를 클라이언트에서 만들지 않는다.
2. 제안 GET /planner/places/coverage?regionCode=kr-45-jeonju 는 선택한 하위 지역의 분류, 출처, 기준일을 돌려준다. 세션 필요. 발행된 항목만 반환한다. 같은 분류에 출처가 여럿이면 탭 하나로 합친다. 미발행 업종은 이유를 표시하고 한옥 등 지원되는 탭은 유지한다. 지역 목록 전체에 업종별 조회를 반복하지 않는다.
3. 제안 POST /planner/places/catalog/search는 세션과 CSRF가 필요하다. 지역과 반경 중 하나만 보낸다. 검색어가 있을 때는 범위 생략도 허용해 기존 요청을 유지한다. 범위가 없을 때 전국으로 넓히려면 사용자가 명시적으로 선택해야 한다. 기존 요청 형식은 호환되지만 응답 필드는 늘었다. 엄격한 디코더는 통합안에 맞춰 재생성한다.

~~~json
{"page":1,"category":"FOOD","scope":{"type":"NEARBY","lat":35.8182727649,"lng":127.1536126138,"radiusM":500}}
~~~

~~~json
{"page":1,"category":"FOOD","query":"한국집","scope":{"type":"REGION","regionCode":"kr-45-jeonju"}}
~~~

4. 지도에서 직접 선택한 중심, 직전 방문 좌표 순으로 사용한다. 둘 다 없으면 지역 선택부터 연다. GPS 권한은 필요 없다. 반경 300·500·1000m는 행정 경계 너머도 포함한다. 직선거리와 도보 소요 시간을 구분한다. 지역 전체는 거리 대신 지점명과 도로명·건물번호를 보여준다. 지역 변경 시 1쪽으로 초기화하고 늦게 도착한 이전 요청은 폐기한다.
5. FULL은 선택 범위와 요청 분류를 모두 발행한 상태다. 결과가 없으면 검색어 수정이나 지역 확대를 제안한다. PARTIAL은 교차하는 지역 또는 요청 업종 중 일부만 지원하므로 ‘일부 지역 정보만 표시돼요’를 붙인다. UNSUPPORTED는 항상 빈 목록과 hasMore=false다. 지원 지역 변경과 직접 입력을 제공한다. 미등록 코드·상위 코드·잘못된 반경은 400 INVALID_QUERY, 세션 만료는 401, 제한은 429, 공급 지연은 오류 상태로 표시한다. 오류를 0건으로 표시하지 않는다.
6. 선택 시 해당 날짜와 시작 시각을 다시 보여준다. previewPlan 후 editPlan의 addVisit에 placeId와 검색 시 받은 catalogRevisionId를 사용한다. 검색은 공유 이벤트나 일정을 만들지 않는다. 저장 전 공개 여부·권한·날짜 버전을 재검사한다. 동행이 날짜를 삭제하면 다시 선택하게 하고, 응답 유실 시 같은 opId로 재시도한다. 이동 시간을 모르면 확인 필요로 둔다. 직접 입력은 custom으로만 만들고 카카오 열람 결과를 복사하지 않는다.

### 데이터 발행과 검증

- 전국 분기 파일을 별도 SEMAS 데이터셋으로 준비한다. 상가업소번호를 external_id로 쓰고 안정적인 공개 ID를 기존 catalog_place_identity, catalog_place_sources, catalog_place_public_ids에서 관리한다. 같은 주소에 여러 매장이 있으므로 주소나 이름만으로 합치지 않는다. 업종 I21201은 CAFE, 나머지 I2는 FOOD, I1은 STAY로 분류하는 파일럿이다. HANOK은 기존 검수 카탈로그를 유지한다.
- catalog_region_source_codes의 공급자·데이터셋·유효일로 원천 시군구를 공개 지역에 대응시킨다. 전주 완산구와 덕진구의 52111·52113을 전주시 단위로 묶는 안은 실제 매핑과 경계를 검증한 뒤 발행한다. 미매핑, 좌표 이상, 식별자 중복은 격리한다. kr-45-jeonju는 R2 예시 코드다.
- planner_region_coverage에는 검증을 통과한 revision·지역·분류와 자료 기준일을 넣는다. planner_place_search는 그 조합과 catalog_place_versions의 복합 키를 동시에 참조한다. region_id는 검색용 상위 묶음일 수 있다. 원천 지역과 소속 관계를 발행 전에 검사한다. 장소명·도로명·좌표는 기존 버전에서 읽는다. 데이터셋별 활성 revision만 조회하며 검수 뒤 catalog_active_datasets를 원자적으로 교체한다. 실패하면 이전 버전을 유지한다. 신규 검색에서 제외돼도 과거 일정의 식별자는 보존한다.
- 지역 검색은 revision·지역·업종 인덱스, 주변 검색은 기존 location의 GiST와 ST_DWithin을 사용한다. 주소와 상호는 공백을 정규화한다. 완전 일치, 접두, 부분 일치 순으로 정렬한 후 주변은 거리, 지역은 이름, 마지막은 공개 ID로 정렬한다. 같은 공개 ID는 한 번만 반환한다. 한 페이지 10건, 3쪽에서는 hasMore=false. 발행 도중 페이지가 바뀌면 공개 ID로 중복을 제거하고 첫 페이지 새로고침을 허용한다.
- 검색어·정밀 좌표를 로그나 방 이벤트에 남기지 않는다. 검색 요청에서 외부 상가 API를 호출하지 않는다. 발행별 매핑 실패율, 업종별 건수 변동, 지역·반경별 p95, 미지원 비율과 지원 범위 내 무결과율을 구분한다. 출시 전 서로 다른 지역과 업종별 독립 표본으로 상위 5개 내 정답률을 재측정한다.

## 장소 추가 후 복귀와 동행 반영

#1003 · v0.6.1 설계 기준. 피그마 26~31번 구역은 전주 한국집 시연용이다. 30·31의 시나리오 선택은 검토자용이다. 실제 앱의 메뉴로 구현하지 않는다.

| 시작 | 웹 | 모바일 | 성공 후 기대 상태 |
|---|---|---|---|
| 1일차 | [시연](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=327-2082) | [시연](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=327-2168) | 16일 4번째, 13시 10분부터 14시 10분까지 |
| 2일차 | [시연](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=327-2254) | [시연](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=327-2340) | 17일 3번째, 11시부터 12시까지 |

1. **조회**. CatalogResult와 Stop의 선택 필드는 branchName, industryLabel, districtName이다. Stop.address도 선택 사항이다. 공개 ID로 최신 발행 버전을 일괄 조인한다. 지점명은 검색 행, 업종은 industry_code 매핑을 사용한다. 검증된 구 이름을 얻지 못하면 생략한다. 원천이 내려가거나 직접 입력인 경우 원천 필드는 null이다. 저장된 이름과 좌표를 우선하며 원천의 좌표가 달라지면 주소를 숨기고 재확인을 요청한다. 이 안은 저장 시점의 주소를 영구 보존하지 않는다.
2. **저장**. preview와 commands 사이에 권한과 버전을 다시 검사한다. 한 요청에 대한 잠금 후 기존 opId가 있으면 행위자와 요청 지문을 비교하고 동일 요청에만 영수증을 재사용한다. 신규 요청만 버전 검사, 방문·구간 변경, revision 증가와 trip_events 기록을 한 트랜잭션으로 수행한다. 응답 유실 시 요청을 바꾸지 않고 재전송한다. 여부를 모를 때 성공으로 추정하지 않는다. 409는 최신본 확인, 422는 조건 변경 후 새 미리보기, 권한 상실은 방 이탈과 로컬 데이터 정리로 분리한다.
3. **복귀**. createdStops의 clientId로 stopId를 찾고 changedDayIds의 최신 Day를 가져온다. Receipt에는 완성된 장소 행이 없다. 위치와 방문 순서는 같은 Stop에서 읽는다. point가 없으면 목록에만 표시한다. 미확정 구간은 0분으로 합산하지 않는다. map_room_pins에 별도 쓰기를 하지 않는다.
4. **동행**. PLAN_CHANGED는 변경 알림이다. actorId로 표시 이름을 확인하고 이전·최신 Day의 stopId 차이로 새 방문을 찾는다. 날짜 이동은 추가와 구분한다. 여러 변경이 합쳐져 단일 작성자를 확정할 수 없으면 ‘일정이 변경됐어요’로 표시한다. 같은 날짜라면 해당 행과 핀을 함께 갱신한다. 다른 날짜라면 현재 스크롤을 유지하고 ‘보기’를 선택할 때만 전환한다. 이미 적용한 revision은 무시하고 누락이 있으면 changes 또는 전체 조회로 복원한다. 소켓과 HTTP 응답의 도착 순서가 뒤바뀌어도 한 번만 표시한다.
5. **검증 한계**. 피그마는 분기별 정적 예시다. 0.85초 전환은 시연용이다. 실제 성공은 서버 응답에 의존한다. 지도 표시 좌표는 시각 예시이며 실제 입구와 도보 시간을 보증하지 않는다. 세부 검색어·업종·시간 입력 전체를 동적 구현한 화면은 아니다.

### 재현

저장소 루트에서 psycopg 3과 로컬 PostgreSQL 바이너리를 사용한다. place_replay.py는 임시 디렉터리에 소켓 전용 클러스터를 생성하고 종료 시 정리한다. V058, model.sql, place_search.sql과 축약한 회원·카탈로그 키를 사용한다.

~~~sh
python3 docs/planning/map-collab/planner-draft/place_replay.py "$(pg_config --bindir)"
~~~

같은 요청의 동시 쓰기, 오래된 날짜 버전, 새 연결에서 방문 및 좌표 재조회, 미발행 업종과 잘못된 장소 키 거부를 확인한다. 고정 지문과 단일 명령을 사용하는 검증 코드다. 실제 응답 본문, 다른 사용자 재전송 차단, PostGIS 반경 성능, Redis·WebSocket 전달과 다중 서버 장애는 구현 후 별도 검증한다.
