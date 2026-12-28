# 온마루 실시간 여행 플래너

2026-12-27 · 검토안 · [장소 검색 체험](place-search.html) · [인터랙티브 보기](prd.html) · [Swagger UI](contracts/swagger.html)

[전국 검색·저장 계약 v0.7](contracts/api-and-data-contracts.md) · [TourAPI 500m 비교](evidence/tour-gap.md)

전국 발행을 목표로 한다. 전주 단독 발행은 과거 시범 설계다. 한옥과 생활 업종을 독립적으로 검색하고 선택한 장소만 일정으로 확정한다.

## 사진·분류·검색 결과가 없을 때 · v0.7.1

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

## 무엇을 지켜야 하는가

지민이 전주한옥마을을 둘째 날로 옮기는 동안 서연이 남부시장에 20분 더 머물기로 했다. 둘 다 편집 내용을 잃지 않고 12시 20분 다도 예약을 지킬 수 있어야 한다.


| 결정 | 주제 | 선택안 |
| --- | --- | --- |
| DEC-01 | 수명 | PLANNER 원본은 유지하고 초대만 72시간으로 제한한다 |
| DEC-02 | 편집 화면 | 세로 연속 목록과 상단 날짜 밑줄을 웹과 모바일에서 공유한다 |
| DEC-03 | 시간 | 미리보기와 확정에 같은 계산기를 쓰고 고정 시각을 보호한다 |
| DEC-04 | 전송 | REST로 변경하고 WebSocket으로 알린다. 여러 서버로 확장할 때 Redis를 검증한다 |
| DEC-05 | 보관 | 초안 자동 반영과 개인 보관을 구분한다 |
| DEC-06 | 확장 | 온이와 소리 코스는 사용자가 고른 방문만 원본에 반영한다 |


기본 범위는 로그인한 일행의 공동 일정과 날짜 간 이동, 예약 시간 보호와 변경 복구, 검토 후 개인 버전 보관이다. 제외 범위는 결제와 실제 예약 대행, 문자 단위 공동 타이핑, 무인 AI 자동 확정, 지도 공간 엔진의 전면 교체다. 방별 명령 순서를 재현하기 쉽고 사용자가 승인한 고정 시각을 검사할 수 있어 서버 검증을 선택했다. 마지막 쓰기 우선은 다른 사람의 수정을 지울 수 있다. 문자 단위 병합은 날짜 간 이동과 예약 검증 비용을 해결하지 못한다.


## 구현 전에 남길 기준선

출시 판단 지표는 두 명의 편집자가 고정 예약을 유지한 채 같은 일정에 도달한 세션 비율이다. 분모는 두 번째 사용자가 입장하고 첫 이동을 시작한 고유 실험 세션, 분자는 2분 안에 양쪽의 날짜·순서·시각·revision이 일치하고 예약 변경과 중복이 0인 세션이다. 중도 이탈과 연결 실패도 분모에 남긴다. 탐색부터 보관까지는 초대 열기 → 가입 → 첫 공동 변경 → 충돌 해결 → 개인 보관의 단계별 전환율로 이탈 지점을 찾는다.

| 담당과 질문 | 변경 전 대조군과 실험 | 계측과 판정 제안 |
|---|---|---|
| FE · 처음 열 때 느린가 | 기존 지도와 새 화면을 구분해 기록하고 새 화면에서 지도 즉시 로드와 목록 우선 로드를 비교 | 실제 모바일·데스크톱별 p75 LCP 2.5초 이하, INP 200ms 이하, CLS 0.1 이하. Lighthouse 모바일 5회 중앙값과 JS 전송량은 별도 기록 |
| FE · 동료 커서 때문에 드래그가 끊기나 | 전체 상태 구독과 날짜별 구독 + 별도 커서 레이어를 같은 포인터 기록으로 비교 | React Profiler로 행별 commit 횟수와 실제 렌더 시간, Performance로 50ms 초과 작업·드롭부터 첫 페인트 p95 100ms 이하. 커서만 움직일 때 방문 행 commit 0회 |
| FE · 늦은 응답이 최신 선택을 덮나 | 7→8→7일 전환 중 조회 응답 역전과 HTTP 성공 전 WS 도착을 재현 | 폐기한 조회 수, 잘못된 날짜 표시와 이중 적용 각 0건. 변경 확정까지 pending 표시 유지 |
| 공동 · 얼마나 빨리 일치하나 | 폴링과 소켓 알림을 같은 두 브라우저에서 비교 | 테스트 러너 하나의 단조 시계로 A 확정 클릭부터 B의 동일 revision 렌더까지 p95 1초 이내. 강제 단절은 재접속부터 일치까지 따로 측정 |
| BE · 경합은 어디서 생기나 | 서로 다른 방과 한 방 집중을 각각 1·5·20명으로 시험 | 명령별 SQL 수, 잠금 대기 p95, 처리량, 정상 쓰기 p95 300ms 이내, 409·422·5xx 별도 집계. 중복 반영 0건 |
| BE · 계산 결과가 같은가 | 완전 탐색과 앞뒤 여유 시간 계산을 같은 seed로 대조 | 허용 위치·도착·지각 오차 0건이 우선이다. CPU 시간·할당량·p95는 별도 측정 |
| BE · 발행 실패를 복구하나 | 커밋 직후 종료, 발행 직후 종료, Redis 30초 차단 | 미발행 최고 나이와 건수, 재시도·중복·복구 시간 측정. 복구 뒤 누락된 revision 0건 |
| BE · 캐시 비용이 줄었나 | 같은 이동 구간을 cold와 warm으로 분리하고 캐시 없이 비교 | hit / (hit + miss), 외부 호출 수, 지연 p95와 오래된 결과 비율. 개선 없으면 캐시를 제거한다 |
| 공동 · 배포가 안전한가 | 같은 변경을 수동 검증과 계약 CI로 각각 리허설 | 커밋부터 스테이징 검증까지 분, 실패 탐지와 이전 버전 복구까지 분을 기록한다 |

위 수치는 신규 실험의 목표다. 신규 기능의 현재값은 미측정이다. 같은 빌드 옵션·기기·망·DB 크기를 고정하고 14일 일반 여행과 60일 299개 방문을 나눈다. 부하는 1분 예열 뒤 5분씩 3회, UI 동작은 조건별 30회 이상 반복한다. 표본이 적으면 분포와 원시 건수를 공개한다. traceId와 opId로 브라우저 타임라인, 서버 span, DB 실행 계획을 연결한다. 로그에는 초대 토큰·대화·메모·정밀 좌표를 남기지 않는다.

### 포트폴리오에 남길 두 가지 이야기

- FE는 드래그 도중 원격 이벤트가 왔을 때의 화면 녹화, 날짜별 구독 전후 flame chart와 재현 테스트를 묶는다. 낙관적 표시가 빨라져도 실제 확정이 늦어질 수 있으므로 두 시간을 함께 보고한다.
- BE는 동시 이동 중 예약을 지킨 트랜잭션 순서도, 잠금 대기 분포, 장애 주입 뒤 이벤트 복구 기록을 묶는다. 방 잠금이 단순한 대신 한 방의 처리량을 제한한다는 비용과 다음 최적화 조건도 명시한다.
- 공동 발표에서는 같은 C23 실행의 시작 상태, 선택한 대안, 변경 전후 수치와 실패 사례를 보여준다. 알고리즘 검사 횟수를 운영 응답 시간 개선율로 환산하지 않는다.


## 사용자 여정과 기능

| 장면 | 사용자 | 행동 | 결과 |
| --- | --- | --- | --- |
| UC-01 | 방장 | 플랜 생성 → 14일 설정 → 초대 → 재진입 | 같은 방과 원본을 연다 |
| UC-02 | 동행 | 스크롤 → 이튿날 선택 → 온마루 검색 → 시간 확인 후 추가 | 목록과 지도의 번호가 같다 |
| UC-03 | 지민 | 전주한옥마을 이동 → 다도 예약 확인 → 대안 선택 | 다도 후 13시 10분에 방문한다 |
| UC-04 | 서연 | 메모 선점 → 연결 끊김 → 복귀 → 차이 확인 | 오래된 탭은 새 편집을 덮지 않는다 |
| UC-05 | 참여자 | 주간표 → 시간 분석 → 검토 → 내 플랜 저장 | 검토한 내용을 개인 버전으로 읽는다 |
| UC-06 | 여행자 | 온기 탐색 → 온이와 대화 → 후보 선택 → 여행 후 일기 | 채팅은 개인에게만 보인다 |


| 기능 | 이름 | 동작 | 방법 | 효과 |
| --- | --- | --- | --- | --- |
| FEAT-01 | 공동 여행 | 초대 후 같은 원본을 연다 | 방 단위 권한과 탭별 세션을 분리한다 | 링크 만료 뒤에도 기존 일행이 다시 편집한다 |
| FEAT-02 | 하루 탐색 | 목록과 지도에서 같은 날을 본다 | 날짜 밑줄은 내 스크롤만 따라간다 | 동료의 이동이 내 지도를 빼앗지 않는다 |
| FEAT-03 | 예약 보호 | 옮길 수 있는 시간을 찾는다 | 두 날짜를 함께 계산하고 늦으면 대안을 제시한다 | 고정 예약을 조용히 미루지 않는다 |
| FEAT-04 | 실시간 복구 | 다른 탭에서 확정한 순서를 복원한다 | 문서 버전의 빈 구간을 조회한다 | 재전송으로 방문이 두 번 생기지 않는다 |
| FEAT-05 | 내 여행 | 검토한 버전을 개인 보관한다 | 서버가 같은 버전의 방문과 구간을 묶는다 | 동료가 다시 편집해도 내 기록을 읽는다 |
| FEAT-06 | 탐색과 회고 | 지도나 온이의 제안을 일정으로 연결한다 | 선택한 후보만 같은 검증을 거친다 | 추천을 잘못 추가하거나 대화가 공유되는 일을 막는다 |


### 웹과 모바일의 동작 합의

웹은 왼쪽 일정과 오른쪽 지도를 유지한다. 모바일은 지도 위 시트를 끌거나 손잡이에 포커스해 펼친다. 지도가 보이면 지도 버튼을 반복하지 않는다. G2 날짜 밑줄과 장소 추가의 테두리·글자, 분석 막대는 녹색 계열로 통일하고 날짜별 경로 구분은 7색과 번호를 함께 쓴다. 진한 막대 위 장소명은 흰색 중간 굵기다. 뒤로가기는 배경 없는 벡터 아이콘, 일기의 이전 장은 얇은 테두리를 쓴다.

제목은 최대 두 줄 후 생략하고 편집 시 전체를 보인다. 조합 중 Enter는 무시한다. 조합 종료 후 Enter·blur·모바일 완료를 같은 저장으로 합치고 실패하면 입력을 보존한다. 장소명도 긴 경우 상세에서 전체를 읽는다. 직접 등록한 장소는 지도 번호의 이중 테두리와 접근성 이름으로 구분한다.

일정 목록을 아래로 스크롤하면 상단 기준선을 지난 날짜가 선택되고 8일차부터 다음 주를 노출한다. 날짜 탭을 직접 누르면 해당 날로 스크롤하며 완료 전에는 중간 날짜로 전환하지 않는다. 드래그 동안 자동 선택을 잠그고 가장자리 스크롤만 허용한다. 키보드와 터치 메뉴에서도 날짜 및 위치를 지정할 수 있다. 변경 결과와 실행 취소는 추가 버튼을 덮지 않는 영역에 알린다.

홈의 소리 코스 미리 듣기 → 지도마루의 경로 확인 → 현재 여행 또는 새 여행 선택 → 미리보기로 연결한다. 온기 레이어는 확대 수준에 따라 축소 안내를 보이고 끄면 기존 지도를 유지한다. 온이의 이전 대화와 현재 여행 제안을 구분한다. 추천을 거절하거나 뒤로 가면 지도와 날짜가 유지된다. 한국어·영어·일본어·중국어에서 긴 이름과 날짜 형식을 확인한다. 저장한 여행은 같은 일정 화면을 읽기 모드로 열고 오늘의 여정과 알림 동의를 분리한다. 일기는 여행 전체에서 네 장면을 고르고 장당 500~900자를 제안한다. 긴 여행도 주차 탭 없이 이어 읽는다. 이 확장 흐름에는 아직 연동 계약이 없는 항목이 있다.


## 장소 찾기와 카카오맵 열람 · v0.5

[웹·모바일 화면 체험](place-search.html) · [검색 계약](contracts/swagger.html) · [통합 OpenAPI](contracts/planner-room.openapi.json)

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

[Swagger UI](contracts/swagger.html)에서 신규 제안과 기존 계약을 전환한다. 신규 18개 작업은 목업 범위다. OpenAPI에서 FE 타입과 Spring 요청 검증을 생성하고 같은 C23 예제로 양쪽을 검사한다. 기존 계약 배포와 데이터 이전은 별도 승인 대상이다. PostgreSQL 검증은 격리된 스키마에서 V058의 방 구조와 회원·장소 대역을 사용했다. 전체 운영 마이그레이션 검증은 남아 있다.

기존 방은 MAP으로 유지한다. 확장 열과 제약을 먼저 배포하고 MAP 회귀 및 구버전 소켓 호환을 검사한 뒤 플래너 입장을 연다. 롤백은 새 쓰기와 방 생성을 먼저 닫고 기존 데이터와 이벤트는 보존한다. 만료일이 없는 방이 남아 있는 동안 예전 NOT NULL 제약을 복구하지 않는다.

### v0.5 플래너 협상안

[통합 OpenAPI](contracts/planner-room.openapi.json)와 [통합 WS](contracts/planner-room.ws.schema.json)는 기존 방 10개와 일정 18개를 연결하고 관리 작업 4개를 제안한다. 기존 계약 파일은 유지한다. v0.3의 작업 개수는 일정 전용이다. 기존 방 엔드포인트는 X-Onmaru-Planner 헤더 값 1, 소켓은 planner=1로 협상한다. 초대 만료는 필수이고 방 만료만 nullable이다. 브라우저에서는 소켓에 사용자 지정 헤더를 요구하지 않는다.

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


## 수용 조건과 장애 재현

| 요건 | 우선순위 | 대상 | 통과조건 |
| --- | --- | --- | --- |
| REQ-01 | P0 | 입장과 재방문 | 초대 발급 72시간 경계에서 신규 가입만 막고 기존 멤버는 편집한다. MAP 회귀 테스트도 통과한다 |
| REQ-02 | P0 | 웹과 모바일의 날짜 동기화 | 7일에서 8일로 스크롤하면 밑줄과 지도만 따라간다. 날짜별 끝에 추가 버튼이 하나씩 있다 |
| REQ-03 | P0 | 고정 일정 보호 | C23에서 409 뒤 새 미리보기는 422다. 두 날짜와 예약은 그대로이며 대안을 승인해야만 변경된다 |
| REQ-04 | P0 | 중복과 유실 복구 | 응답 유실 뒤 같은 명령을 다시 보내도 이벤트는 하나다. 접속 복구 후 양쪽 목록의 순서와 버전이 같다 |
| REQ-05 | P0 | 검토와 보관 | 검토 뒤 다른 사람이 편집하면 재검토한다. 기존 개인 사본은 변하지 않는다 |
| REQ-06 | P1 | 추천과 일기 | 추천 거절 시 변경 0건. 같은 생성 재시도는 1회만 계산하고 다시 읽기는 무료다 |


| 실패 | 상황 | 영향 | 방어 |
| --- | --- | --- | --- |
| FAIL-01 | 초대 만료 | 잘못된 사람이 진입한다 | 가입 트랜잭션에서 만료와 철회를 다시 확인한다 |
| FAIL-02 | 화면 경합 | 오래된 지도가 목록을 가린다 | 조회 세대를 검사하고 이전 응답을 폐기한다 |
| FAIL-03 | 예약 충돌 | 다도에 10분 늦는다 | 저장을 중단하고 가능한 다음 위치를 보여준다 |
| FAIL-04 | 전파 누락 | 동료가 과거 버전을 본다 | HEAD와 변경 이력을 비교해 빠진 날짜를 재조회한다 |
| FAIL-05 | 보관 경합 | 다른 일정을 저장한다 | 여행 전체 버전을 대조하고 변경일을 다시 보여준다 |
| FAIL-06 | 중복 생성 | 같은 일기에 두 번 차감한다 | 월별 한도 행을 잠그고 작업 식별자로 중복을 막는다 |



## 팀별 개발 순서

| 단계 | 작업 | 담당 | 통과조건 | 되돌리기 |
| --- | --- | --- | --- | --- |
| WAVE-01 | 계약 고정 | 공동 | 기존 방과 신규 방 응답 분리, C23 목업과 기준선 기록 | 신규 진입 숨김 |
| WAVE-02 | 계산과 편집 | FE · BE | 두 날짜 원자성, 60일 경계와 예약 회귀 통과 | 편집 쓰기 차단 후 읽기 유지 |
| WAVE-03 | 실시간 전파 | 플랫폼 | 두 탭과 두 서버에서 유실·역전·재접속 검증 | 신규 소켓 협상 중단 후 읽기 전용 |
| WAVE-04 | 검토와 보관 | 공동 | 버전 경합과 개인 데이터 격리 검증 | 보관 생성만 중단 |
| WAVE-05 | 추천과 여행기 | 확장 | 추천 동의와 일기 중복 차감 방지 확인 | 외부 생성 작업 중지 |


각 행은 직전 단계의 검증 결과에 의존한다. 첫 단계부터 FE는 목업으로, BE는 독립 DB와 명령 검증으로 병행한다.


## 근거와 판정 순서

[기획 이슈 #1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) · [Figma OnMaru](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2). 화면 번호는 기존 FE 대조표 기준이다. 아래 부록은 기존 설계 기록이다. 최신 화면 동작은 본문, 필드 타입은 v0.3 기계 계약, 현행 구현은 저장소 코드와 적용된 마이그레이션을 따른다. 차이는 승인 전 계약 테스트로 확정한다.


## 부록 FE · 온마루 여행 플래너 FE 기획 · 둘이 편집해도 내가 보고 있던 일정 지키기

2026-12-23 · [#1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) · [Figma 최신 사용 흐름](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2) · [BE 설계와 ERD](../../../../planning/map-collab/journey-planner-be.md)

**첫 시연은 두 브라우저로 한다.** 지민이 전주한옥마을을 둘째 날로 옮기는 동안 서연이 남부시장 체류 시간을 바꾼다. 지민에게 바뀐 도착 시각을 보여 주고 다시 놓을 기회를 준다. 연결을 끊었다 복구해도 두 사람의 목록, 지도, 계획표가 일치하고, 저장본에는 검토한 내용만 남아야 한다.

이 문서는 화면을 제품으로 만들기 위한 제안이다. Figma에서 확인한 배치와 화면 전환 예시, 아래에서 제안하는 실제 동작을 구분한다. 기존 FE 협업 영역은 6절에서 정적으로 검토했다. 실제 성능은 측정 전이다. 기존 [PRD](../../../../planning/map-collab/journey-planner-v5-prd.md)와 [여러 날 방문 제안](../../../../planning/map-collab/multi-day-visits-and-plan-export.md)의 화면 설명이 다르면 아래 기준으로 검토한다.

**바로 작업하려면** [OpenAPI](../../../../planning/map-collab/planner-draft/planner.openapi.yaml)와 [예시 데이터](../../../../planning/map-collab/planner-draft/examples.json)를 열고 6절 현행 코드 → 7절 인수 테스트 → 8절 협의표 → 9절 실험 순으로 검토한다.

<a id="planner-experience"></a>

## 핵심 경험 · 일정이 바뀌면 가능한 자리를 다시 보여 주기

**첫 시연의 완성형**. 지민이 한옥마을을 둘째 날로 옮기려 한다. 다음 약속은 12시 20분 다도 체험이다. 처음에는 10분 여유가 있지만, 서연이 시장에서 20분 더 머물기로 한다. 온마루는 늦는 이유와 **체험 뒤 13시 10분에 갈 수 있는 대안**을 보여 준다. 사용자가 승인하기 전까지 예약과 원래 방문을 지킨다.

[BE의 시간 계산과 동시성 규칙](../../../../planning/map-collab/journey-planner-be.md#planner-engine)과 [C23 공통 예제](../../../../planning/map-collab/planner-draft/schedule-c23.json)를 기준으로 만든 개발 제안이다. 기존 G2 일정 목록과 장소 추가·순서 변경·시간 분석 화면을 사용한다. 지도 조회 개선은 [별도 10절](#viewport-fe)에 둔다.

### 1. 사용자가 결정을 내리는 순간

| 상황 | 웹 | 모바일 |
|---|---|---|
| S02에서 새 장소 추가, S36에서 이동, S49에서 온이 추천 채택 | 기존 일정의 두 행 사이에 예상 방문과 앞뒤 이동 시간을 넣는다. 사이드바 안에서 바로 비교한다. | 손잡이를 짧게 누르면 ‘날짜와 위치 선택’을 연다. 길게 누른 채 달력 위에 머물면 그날만 미리 본다. 키보드와 터치 모두 같은 위치 선택을 쓴다. |
| 넣을 수 있음 | ‘10:50~11:50 전주한옥마을’ 아래에 ‘다도 체험까지 10분 여유’를 표시한다. 다른 행은 유지한다. | 시트 안에 앞 장소 → 새 방문 → 다음 약속만 남기고 확정 동작은 하단에 한 번 둔다. |
| 동료가 수정함 | ‘서연이 남부시장에 20분 더 머물기로 했어요.’ 변경된 종료 10:40 → 11:00을 보여 주고 예전 미리보기는 확정할 수 없게 한다. | 시트 높이와 입력을 유지한다. 변경 안내는 한 번만 읽는다. 작성자를 모르면 ‘남부시장 일정이 바뀌었어요’로 표시한다. |
| 예약과 충돌함 | ‘12:20 다도 체험에 10분 늦어요’와 예상 도착 12:30을 보여 준다. ‘체험 뒤 13:10에 넣기’와 ‘직접 조정’을 제공한다. | 첫 화면에 사유와 다음 가능한 자리 하나를 보여 준다. 다른 날은 날짜 선택에서 찾는다. 닫으면 원래 자리로 돌아간다. |
| 대안 선택 | ‘13:10~14:10 · 체험에서 도보 10분’을 서버에서 확인한 뒤 ‘2일차로 옮기기’로 확정한다. | 확정하면 2일차에 밑줄을 옮기고 새 행으로 스크롤한다. 실행 취소 안내가 장소 추가 버튼을 가리지 않게 한다. |
| S21~23 검토 | 변경된 두 날의 체류·이동·대기를 비교한다. 주간 분석과 저장에서 같은 합계를 쓴다. | 해당 주의 날짜별 막대에서 변경한 날로 바로 돌아간다. 주 전체를 다시 선택시키지 않는다. |

**정시 도착과 빈 시간은 구분한다.** 대안에서 시장 종료는 11:00, 체험 장소 도착은 11:10, 체험 시작은 12:20이다. 체험 전 대기 70분과 하루 활동 4시간(체류 210분 + 이동 30분)을 따로 보여 준다. 하루 전체 범위 09:00~14:10을 활동 5시간 10분으로 표시하면 오류다. 비용은 입력한 1곳 10,000원이며 3곳은 미입력이다.

### 2. 어디에 넣을지 제안하는 규칙

1. 사용자가 정한 날짜와 위치부터 확인한다. 가능하면 그 자리를 유지한다. 문제가 있거나 ‘다른 자리 찾기’를 눌렀을 때만 후보를 펼친다. 새 화면이나 상시 추천 배너는 추가하지 않는다.
2. 이미 읽은 날짜에서 고정 약속, 하루 종료, 이동 시간을 검사한다. 확인 가능한 후보를 먼저 보여 주고 나머지는 ‘이동 시간 확인 필요’로 구분한다. 새로 생기는 앞뒤 이동과 원래 자리의 연결 시간도 확인한다. 모르는 시간을 0분으로 넣지 않는다.
3. 같은 날을 우선하고, 기존 일정 중 시각이 바뀌는 방문 수 → 추가 이동 분 → 사용자가 고른 자리와의 순서 차이 → 날짜·순번으로 정렬한다. 추가 이동은 새 두 구간 합계에서 사라진 직행 구간을 뺀다. 다른 날 이동은 원본 구간 변화도 포함한다. 상위 세 곳까지만 보여 준다. 순서 비교가 어려운 다른 날은 기존 방문 수와 이동 차이를 먼저 쓰고 날짜·순번으로 마무리한다.
4. 예를 들어 ‘다도 체험 뒤 · 13:10~14:10 · 기존 예약 유지’로 선택 근거를 표시한다. 합리적인 자리가 없으면 다른 날짜 선택과 이동 시간 입력을 제시한다. 고정 시각 해제, 체류 단축, 다른 사람의 일정 삭제를 자동 실행하지 않는다.
5. 초기 범위는 사용자가 연 날짜다. 다른 주를 선택하면 그 주를 먼저 읽는다. 휴대폰에서 60일 전체를 불러오거나 후보마다 서버를 호출하지 않는다. 여행 전체 비교는 BE 후속 제안이다. 온이 설명은 확정된 시각과 후보만 사용한다.

### 3. FE 구현을 다섯 단계로 나누기

| 순서 | 개발할 부분 | 성공 기준 |
|---|---|---|
| ① 일정 데이터 | dayId별 방문 순서, stopId별 상세, 인접한 쌍의 구간을 저장한다. 사용자 입력은 확정본 밖에 둔다. | 같은 장소를 다른 날 재방문해도 서로 다른 기록이다. |
| ② 기기 내 계산 | 드래그 시작 시 영향 날짜의 시간 한계를 계산한다. 포인터가 같은 두 이웃 사이에 있는 동안은 다시 계산하지 않는다. | 드래그 중 preview 호출 0건. 후보의 여유와 상세 시간은 BE의 예제와 일치한다. |
| ③ 화면 갱신 | 드래그 그림자·시간 안내만 별도 구독한다. 리스트는 변경된 날짜와 행, 지도는 바뀐 핀과 이동 구간만 갱신한다. | 커서만 움직일 때 일정 행 커밋 0건. 기존 약속과 첫 표시 행의 위치가 튀지 않는다. |
| ④ 동시 편집 | 확정본 위에 이번 의도만 그린다. 놓으면 preview를 한 번 보내고 사용자가 확인하면 같은 명령으로 editPlan을 호출한다. | 늦은 응답이 최신 미리보기를 덮지 않는다. 재시도 시 중복 방문 0건. |
| ⑤ 복구와 검토 | 원본·목적지 양쪽 결과를 모아 목록, 합계, 지도에 한 번에 적용한다. 검토 버전 변경 시 다시 확인한다. | 주를 가로질러 옮겨도 중복·유실된 중간 화면 0개. 두 사용자의 저장 전 검토가 같은 revision에서 일치한다. |

**어떤 변경이 계산을 무효화하는가.** 후보는 플랜 ID, 두 날짜의 버전, 메타 버전, 원본 방문 버전, 이웃 ID, 이동 수단·분, 체류와 고정 시각을 기준으로 다시 계산한다. 화면 요청마다 별도 순번을 붙여 취소 뒤 늦게 온 결과를 버린다. 메모 변경은 본문과 검토만 갱신한다. 임대 변경은 조작 가능 여부를 재검사한다. 계산 결과가 같아도 권한이나 편집권을 얻었다고 간주하지 않는다.

**7→8일차를 넘을 때**. 원본과 대상이 서로 다른 주라면 두 `readPlan(anchorDayId)` 응답을 임시로 모은다. 두 응답의 planRevision이 같고 이번 명령의 영수증에 있는 planRevision 이상일 때만 한 번에 반영한다. 같아질 때까지 무제한 호출하지 않는다. 한 번 재조회해도 다르면 마지막 일관된 화면에 ‘변경 내용 확인 중’을 남기고 동기화 후 재시도한다. 다른 변경 알림이 더 있다면 7.2절의 누락 복구까지 끝내고 저장을 연다. 한 주만 표시 중이면 다른 주를 무효화하고 다음 진입 시 읽는다. 예전 상세를 최신 summary와 섞어 보여 주지 않는다.

### 4. 함께 실행할 테스트와 포트폴리오

| 사례 | FE와 BE가 같이 재현할 입력 | 기대 결과 |
|---|---|---|
| C23 예약이 있는 날짜로 이동 | 목업의 `before → preview → remote → stale → conflict → alternative` 순서로 재생 | 10분 여유 → 옛 버전 409 → 새 버전 10분 지각 422 → 13:10 대안 200. 대안 확정 전 A의 쓰기 0건 |
| C24 이동 시간 미정 | 다도 체험 직전 구간을 미정으로 변경했다가 0분으로 확인 | 미정에서는 정시 보장 문구 없음. 확인 뒤 여유 재계산. 고정 시작 12:20은 유지 |
| C25 주 경계와 역순 수신 | 7일차 마지막 방문을 8일차로 이동. 응답과 WS 도착 순서를 뒤집고 원본 주 조회만 지연 | 보이는 방문이 두 곳에 동시에 나타나지 않는다. 이전 응답이 더 최신 화면을 되돌리지 않는다. |
| C26 저장 중 변경 | R43 검토 중 동료가 메모만 변경하고 A가 R43으로 보관 | 검토 갱신 후 새 버전으로 저장. 기존 개인 사본 불변. 시간표 재계산 불필요 |
| C27 긴 여행 | 60일·299방문에서 300번째 추가와 301번째 추가를 차례로 실행 | 300번째 성공, 301번째는 PLAN_LIMIT과 함께 입력 보존. 기존 방문 이동은 계속 허용 |

C23의 JSON은 마지막 대안 미리보기까지 제공한다. 최종 확정·전파는 C3 방식으로 따로 검증한다. C24~27은 통합 테스트 계획이다. **FE 비교 실험**은 같은 드래그 경로를 전체 목록 구독, 날짜별 구독, 행별 구독에 재생한다. 한 번에 한 조건만 바꾼다. 390px 모바일과 1320px 웹에서 드래그 프레임 p95, 포인터 입력→후보 표시 p95, 행 커밋 수, 주 경계 스크롤 오차, 확정→상대 화면 반영을 기록한다. C23에서는 대안을 선택해 일정을 마치기까지 탭 수와 실패 후 재입력 횟수도 잰다.

**팀이 먼저 합의할 세 가지**. 고정 약속 자동 변경 금지, 미정 이동과 확인된 0분 구분, 충돌 뒤에는 사용자가 대안을 확인하고 확정하기다. FE는 C23 JSON으로 화면과 복구를 만들고 BE는 동일 입력으로 preview·확정의 일치와 원자성을 검증한다. [일정 계산 실험](../../../../planning/map-collab/planner-draft/schedule_replay.py)의 계산 횟수는 FE 렌더링 실적과 구분한다.

## 1. 화면을 따라 정하는 출시 범위

| 우선순위와 근거 화면 | 사용자가 끝내는 일 | 구현과 디자인에서 채울 부분 |
|---|---|---|
| P0 [S01 · 편집](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-5), S08~10, S17~18D | 제목을 수정하고 여행 기간을 고른다 | 제목은 30자 제안, 모바일 두 줄. 한글 조합 중 Enter 무시, 완료·blur는 한 번만 전송. 실패 시 입력 유지. 서울 날짜로 양 끝 포함 1~60일, 단축 전 제외될 방문과 이동·취소 선택 표시 |
| P0 [S01S · 경계](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1707) → [S01A · 둘째 날](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1736) | 하루씩 읽거나 날짜를 바로 찾는다 | G2 연속 목록과 고정 달력. 선택·밑줄·추가는 초록, 지도 경로는 S44의 7색과 번호. 다음 날 버튼, 모바일 지도 버튼, 중복 저장 버튼 제외 |
| P0 [S02~07C](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-162), S26~30, S45~47 | 날짜 끝이나 두 방문 사이에 장소·비용·메모를 넣는다 | 온마루 검색과 독립 입력, 카카오맵 열람을 분리한다. 검색어와 결과를 입력란으로 넘기지 않는다. 식당·숙소는 이름만으로 추가, 유형별 기본 그림과 위치 지정은 선택. 주소 실패 시 핀 또는 위치 미정 유지. 지출 미입력과 0원 구별 |
| P0 [S36D~F](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1275), S35~39 | 재정렬·날짜 이동·삭제 후 결과를 확인한다 | 사진·오른쪽 시각·손잡이 유지. 드래그 도중 원격 변경, 대상 삭제, 이동 불가, 실행 취소 거절 시안을 추가한다 |
| P0 [S31~34](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1497) | 친구를 초대하고 다른 사람이 편집하는 장소를 확인한다 | 초대 만료·정원 초과·읽기 전용·임대 만료·재접속 표시. 참여자 색과 커서 색을 맞추고 이름 병기. 공유 메모와 개인 대화 범위 표시 |
| P0 [S21~25](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1324), S40~40C | 한 주의 부담을 비교하고 여행 전체를 내 플랜에 저장한다 | 웹은 시간 격자, 모바일은 날짜별 목록과 막대. 체류·이동 범례와 숫자 병기. 검토 중 변경 시 바뀐 날짜만 강조. 저장 후 개인 사본 읽기와 원본 편집 구분 |
| P1 [S01D/B/E](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1577), S01C | 온기를 확인하거나 지도마루에서 주변 장소를 골라 담는다 | 기준일·집계 지역과 축소 안내. 정보 없음과 한적함 구분. 온기 끄기와 도구 분리. 플랜에서 돌아오면 지도 중심·줌·선택 장소 복원 |
| P1 [S48~50](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-699), S11~16 | 이전 대화나 새 추천에서 장소만 가져온다 | 대화 없음·추천 없음·이미 담음·생성 중단 구분. 날짜와 시각을 확인한 뒤 일반 방문 추가와 같은 명령 사용. 대화 원문 공유 금지 |
| P2 [S41~43](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-274), S21P1/P2 | 저장한 여행을 다시 읽거나 PDF로 남긴다 | 최신 4장 일기 기준. AI 상상임을 명시하고 생성 중·한도·재열람 구분. 내 여행은 무배경, 이전 장은 얇은 테두리. PDF는 선택 주와 전체 기간을 구분하고 인쇄 미리보기 확인 |

P0는 초대 → 한옥·내 장소 추가 → 함께 이동 → 검토 → 보관 → 다시 열기가 끝나는 범위다. 온기·온이·PDF가 실패해도 이 경로를 막지 않는다. 온이의 여행 당일 알림은 권한과 발송 정책 합의 전까지 화면 내 오늘 여정만 제공한다.

<details>
<summary>작업별 웹·모바일 Figma 링크와 API 대응표 펼치기</summary>

### Figma에서 구현 항목 찾기

[사용 흐름 섹션](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2)에서 S 번호가 붙은 웹 75개, 모바일 75개와 공통·보조 프레임 7개를 이름으로 대조했다. 대표 화면은 직접 열어 확인했다. 아래 표는 프레임과 작업의 대응이며 모든 상태의 시각 검수가 끝났다는 뜻은 아니다. 웹 전용 S03B는 유형 예시, 모바일 전용 S01C는 온이 선택이다.

| 작업 | 웹 | 모바일 | 연동 범위 | 검증 |
|---|---|---|---|---|
| 진입·목록·제목 | [S01-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-5) [S01A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1553) [S01S-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1426) [S08-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-489) [S09-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-646) [S10-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-804) | [S01-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1623) [S01A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=271-1736) [S01S-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=299-1707) [S08-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2015) [S09-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2117) [S10-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2220) | findRoomPlan → createPlan 또는 readPlan, rename. 패널 접기는 로컬 | C6·8 |
| 지도 | [S01B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1895) [S01D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-1577) [S01E-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=301-2220) [S30-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-755) | [S01B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=176-426) [S01C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=176-452) [S01D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=177-430) [S01E-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=177-477) [S30-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1259) | map/info·heat → addVisit. 겹친 경로 필터와 오늘 안내는 로컬 | C6·8 |
| 검색·직접 장소 | [S02-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-162) [S03-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-194) [S03A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=221-1111) [S03B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=133-586) [S03C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1597) [S04-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-235) [S06-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-292) [S07-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-332) [S07A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1095) [S07B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1099) [S07C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1097) [S26-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-124) [S27-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-149) [S28-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-166) [S29-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-198) | [S02-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1725) [S03-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1757) [S03A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=221-1143) [S03C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1643) [S04-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1798) [S06-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1855) [S07-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1895) [S07A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1217) [S07B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1221) [S07C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1219) [S26-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-251) [S27-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-276) [S28-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-293) [S29-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=147-325) | previewPlan → editPlan. addVisit·updateVisit·removeVisit, 위치 실패 시 null | C9·16 |
| 기간·색상 | [S17-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1031) [S18-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1116) [S18A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1095) [S18B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1097) [S18C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1099) [S18D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1130) [S44-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1112) | [S17-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2424) [S18-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2509) [S18A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1384) [S18B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1386) [S18C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1388) [S18D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=220-1419) [S44-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1796) | 달력 탐색은 로컬, 적용 시 shiftRange·resizeRange·setPalette | C10 |
| 방·임대·기록 | [S31-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1497) [S32-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1544) [S33-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1579) [S34-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1600) [S35-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1615) | [S31-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1813) [S32-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1860) [S33-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1895) [S34-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1916) [S35-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1931) | 방 상세·초대·포커스·listLeases·listChanges. 복원 보류 | C4·7·12 |
| 순서·메모·삭제 | [S36-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1646) [S36A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-2) [S36B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1179) [S36C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1186) [S36D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-323) [S36E-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-644) [S36F-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-369) [S37-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1673) [S38-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1750) [S39-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1765) [S45-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1150) [S46-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=79-276) [S47-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=88-1989) | [S36-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1962) [S36A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-742) [S36B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1301) [S36C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=222-1308) [S36D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1275) [S36E-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=193-1576) [S36F-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=197-1089) [S37-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1989) [S38-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-2066) [S39-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-2081) [S45-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=64-1834) [S46-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=79-641) [S47-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=88-3792) | moveVisit·updateLeg·removeVisit, acquireLease → renewLease → saveMemo 또는 updateVisit → releaseLease | C1~4·11 |
| 검토·PDF·보관 | [S21-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1324) [S22-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1396) [S23-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1462) [S24-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1540) [S25-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1615) | [S21-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2722) [S22-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2799) [S23-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2873) [S24-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2945) [S25-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-3015) | 해당 주 readPlan, 전체 reviewPlan → saveExport. 인쇄는 FE | C5·13·15 |
| 개인 기록 | [S40-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-193) [S40A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=223-1205) [S40B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=190-27) [S40C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-304) [S41-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-274) [S41B-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-3) [S41C-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-22) [S41D-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-41) [S42-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-329) [S43-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-349) | [S40-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-421) [S40A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=223-1315) [S40B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=190-146) [S40C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-391) [S41-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-502) [S41B-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-162) [S41C-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-181) [S41D-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=191-200) [S42-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-557) [S43-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=59-577) | listMyPlans → readPlan, listExports → getExport, requestDiary → getDiary | C5·13, BE B4 |
| 개인 탐색·추천 | [S11-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-855) [S12-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-877) [S13-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-906) [S14-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-938) [S15-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-981) [S16-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-1019) [S48-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-699) [S49-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1046) [S49A-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=196-10) [S50-W](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=188-41) | [S11-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2248) [S12-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2270) [S13-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2299) [S14-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2331) [S15-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2374) [S16-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2412) [S48-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1399) [S49-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=186-1433) [S49A-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=196-153) [S50-M](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=188-512) | explorations → 완결된 추천 선택 → previewPlan → editPlan | C14 |

공통 검색은 [S02A-X](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=133-178) · [S02B-X](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=118-2003) 화면을 따른다. 인쇄는 [S21P1](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1658) · [S21P2](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=263-1697)에 연결한다. 보조 설명 프레임 세 개는 핀 선택 → 방문 상세 → 팀 메모 전환을 가리킨다.

</details>

## 2. 스크롤·지도·드래그가 서로 싸우지 않게 하기

**선택 날짜의 소유자는 한 번에 하나다.** 웹은 왼쪽 패널만 스크롤하고 모바일은 시트를 펼친 뒤 내부 목록이 스크롤을 이어받는다. 시트를 내릴 때는 목록 최상단이나 손잡이에서만 시트로 제어를 넘긴다.

| 입력 | 목록과 달력 | 지도 |
|---|---|---|
| 손으로 스크롤 | 일자 헤더가 고정 달력 하단을 통과하면 선택 변경. 마지막 날이 짧으면 바닥 도달 시 마지막 날 선택. 7→8, 14→15 등 경계에서만 주 범위를 넘긴다 | 기존 마커 강조만 변경. 사용자가 움직인 지도 중심은 유지 |
| 날짜 탭·키보드 | 해당 dayId로 이동. 도중에 지나친 날짜는 무시. 도착 또는 사용자의 스크롤 개입 시 자동 이동 해제 | 해당 날짜의 좌표 있는 방문에 한 번 맞춤. 빈 날은 기존 지도 유지 |
| 핀 선택 | stopId로 해당 행에 초점. 같은 좌표면 날짜·시각 선택 목록을 먼저 표시 | 지도 선택이 다시 스크롤 이벤트를 만들지 않도록 입력 출처 구분 |
| 손잡이 드래그 | 짧은 탭은 이동 메뉴, 길게 누르면 드래그. 가장자리 자동 스크롤, 날짜 위에 머물면 대상 일자 미리보기. 놓을 때 1회 전송 | 임시 경로는 점선. 취소 시 원래 날짜·스크롤 복원 |

- 각 날짜의 높이를 측정하고 헤더 위치는 관찰자로 추적한다. 이미지 자리를 먼저 확보하고, 앞쪽에 원격 삽입이 오면 화면 첫 방문의 ID와 픽셀 오프셋을 복원한다. 긴 일정에서만 날짜 단위 가상화를 비교한다. 드래그 원본과 포커스 행은 유지한다.
- 각 날의 마지막에만 ‘장소 추가’를 둔다. 빈 날은 날짜와 한 개의 추가 동작을 한 행으로 묶는다. 구간을 누르면 수단·시간과 ‘이 사이에 추가’를 제공한다. 지도 선은 방문 순서이며 길 안내로 표시하지 않는다. 위치 미정 구간을 건너뛰어 두 핀을 잇지 않는다.
- 합계는 날짜별 체류와 확인된 이동의 합이다. 대기는 따로 표시한다. 이동 미정이면 ‘이동 1구간 미정’과 확인된 소계를 노출한다. 주간 막대는 같은 분 단위 축을 쓰며 3시간을 넘으면 축을 함께 늘린다. 7일 이하면 주 탭을 숨기고 60일의 마지막은 57~60일차다.
- 320·390·768·1320px, 글자 확대 200%, 긴 한글·영문 제목, 일본어·중국어 줄바꿈을 확인한다. 손잡이·날짜 버튼은 최소 44px 터치 영역을 확보한다. 키보드 이동 메뉴에 날짜와 앞뒤 장소를 제공하고 변경 결과는 보조기기에 한 번만 알린다. 모션 감소 시 즉시 이동한다.

## 3. FE가 책임지는 동시성

서버 확정본을 `daysById / stopsById / stopIdsByDay / legs`로 저장한다. 렌더 키는 stopId다. 같은 장소를 두 번 방문해도 구분된다. `pendingByOpId`의 낙관적 변경과 `draftByStopId`의 미저장 입력은 별도로 둔다. 지도 SDK 객체, 스크롤 위치, 커서는 공유 여행 데이터에 넣지 않는다.

1. **읽기 경합** — 검색어·지도 범위·온기 표시 여부를 요청 키로 삼는다. 이전 읽기는 취소하고 가장 최근 세대의 응답만 반영한다. 잠깐 껐다 켜도 과거 응답이 새 레이어를 덮지 않게 한다. 지도 이동 종료 후 같은 범위의 진행 중 요청을 합친다. 늦은 검색 결과가 ‘내 장소’ 입력을 초기화하면 실패다.
2. **쓰기 경합** — 서버 호출 전에 대상 일자 버전, stopId, 이웃 ID와 opId를 고정한다. 겹치는 날짜의 쓰기는 큐에 넣고 앞 명령 확정 후 재검증한다. 무관한 메모 편집은 독립 진행한다. 다른 탭도 별도 세션이다. 전송 후 취소·타임아웃을 서버 실패로 단정하지 않는다.
3. **확정과 복구** — [BE 연동 규약 4.3](../../../../planning/map-collab/journey-planner-be.md)에 따라 WS의 `PLAN_CHANGED`는 다시 읽을 날짜를 알려 준다. 내 opId가 먼저 도착해도 HTTP 영수증에서 처리 결과와 생성된 stopId를 확인한다. 알림만으로 적용한 revision을 올리지 않는다. 번호가 비면 `changes`로 누락된 날짜를 찾고, 이력이 끊겼으면 요약과 현재 주를 다시 읽는다. 늦게 도착한 응답으로 확정 버전을 낮추지 않는다. 쓰기 결과가 불명확하면 같은 본문과 opId로 재시도한다.
4. **충돌** — 내 변경 한 건의 미리보기만 걷어낸다. 전체 화면을 옛 캐시로 되돌리면 서연의 수정도 사라진다. `409`에서는 최신 순서와 내 의도를 병기한다. 다시 적용은 새 버전·새 opId다. ‘실행 취소’도 현재 상태를 검증하는 역명령이다. 권한이 사라지면 구독과 민감 캐시를 정리한다.
5. **저장** — 제목의 자동 반영은 공동 초안에 한정한다. 미확정 쓰기가 있으면 검토 확정을 잠시 막고 이유를 표시한다. 검토한 전체 여행 버전만 보관한다. PDF와 일기는 저장본 버전을 표시한다.

React를 쓴다면 행 단위 구독과 참조 유지로 변경된 행만 다시 그린다. 지도는 stopId별 마커 레지스트리에서 차이만 적용한다. 커서는 프레임 단위로 합치고 오래된 좌표는 버린다. 일정 명령은 버리지 않는다. 지도 SDK·PDF·일기 모듈의 지연 로딩은 첫 목록 표시와 지도 사용 가능 시각을 같이 측정해 결정한다.

## 4. 둘이 같은 데이터로 재현할 인수 테스트

[BE의 명령과 테스트](../../../../planning/map-collab/journey-planner-be.md)에서 같은 식별자를 쓴다. 예시는 2027년 1월 16일 시작, 아시아/서울 기준이다. 시간은 사용자가 확인한 예시다.

| ID | 두 브라우저에서 하는 일 | 화면에서 확인할 결과 |
|---|---|---|
| C1 정상 이동 | 1일차 경기전 10:00~10:40 → 도보 20분 → 오목대 11:00~11:40 → 도보 10분 → 전주한옥마을 11:50~12:50. 마지막 방문을 2일차 풍남문 09:00~09:30 → 도보 10분 → 남부시장 09:40~10:40 뒤로 옮긴다. 새 이동 10분 확인 | 1일차 2곳·100분, 2일차 3곳·170분. 한옥마을 10:50~11:50, 방문 메모 유지. 두 날 합계 270분. 지도 선은 각각 1개·2개 |
| C2 동시 편집 | C1을 초기화. A가 드래그 중 B가 남부시장 체류를 60→80분으로 먼저 확정 | A의 옛 요청 거절. ‘남부시장 일정이 20분 늘었어요. 11:10에 넣을까요?’ 재확인 후 12:10 종료. B의 변경 보존 |
| C3 역순·중복 | A가 놓자마자 응답을 지연하고 WS를 두 번 전달하거나 한 건 누락한다. 같은 요청 재시도 | 이동과 알림은 각 1회. 누락 시 동기화 상태 후 양쪽 순서·합계가 같아진다 |
| C4 임대·삭제 | 같은 계정 다른 탭에서 메모 편집. 첫 탭 통신 중단 후 다른 사람이 삭제 | 만료된 입력을 자동 전송하지 않는다. 삭제 안내와 초안 복사, 다음 행 초점. 삭제된 방문이 되살아나지 않는다 |
| C5 보관 | 검토 중 상대가 편집. 재검토 후 저장 버튼 연타, 초대 만료 뒤 개인 보관본 열기 | 옛 검토는 교체되지 않는다. 저장본 1개, 보관 시점의 일정만 열림 |
| C6 지도 경합 | 온기 켜기 → 지도 이동 → 끄기, 응답은 역순 도착. 7일차에서 8일차로 스크롤 | 온기 잔상과 불필요한 지도 재중심 0건, 둘째 주 밑줄과 날짜 일치 |

## 5. 포트폴리오 실험 계획

아래 수치는 **출시 후보 목표**다. 측정값은 아직 없다. 먼저 정확성을 통과한 뒤 같은 커밋의 기능 플래그로 한 번에 한 변경만 비교한다.

| 질문 | 대조군 → 실험군 | 측정 방식과 목표 |
|---|---|---|
| 첫 화면이 가벼워졌나 | SDK·PDF 동시 로드 → 목록 우선, 부가 기능 분할 | Lighthouse 모바일 5회 중앙값, 번들 전송량, LCP 요소와 지도 준비 시각. 현장 LCP p75 ≤ 2.5초, INP p75 ≤ 200ms를 별도로 추적 |
| 커서가 움직일 때 목록이 다시 그려지나 | 상위 전체 구독 → 행별 구독·커서 격리 | 20명 모의 커서 10Hz 60초. React Profiler에서 커서만으로 발생한 방문 행 커밋 0회. 초당 프레임·장시간 작업도 기록 |
| 60일을 내려도 날짜가 맞나 | 전체 렌더 → 날짜 단위 가상화 | 60일·300방문 합성 데이터로 7↔8, 56↔57 경계 각 30회. Performance trace의 프레임 간격 p95 ≤ 32ms, 선택 오류 0건. 개선이 미미하면 단순 목록 유지 |
| 낙관적 이동이 안전한가 | 응답 후 렌더 → 로컬 미리보기와 서버 검증 | 놓기부터 첫 화면 반영 p95 ≤ 100ms, 커밋 후 상대 화면 반영은 별도 집계. C1~C5 각 100회 후 유실·중복 0건 |
| 탐색이 편집을 방해하나 | 모든 이동마다 조회 → 이동 종료 시 병합·오래된 응답 무시 | 동일 10회 지도 이동에서 요청 수·전송량·마지막 유효 결과 지연 비교. C6 실패 0건 |

**측정 절차** — 프로덕션 빌드, 동일 브라우저 버전·기기·네트워크 설정·데이터 시드 고정. 14일·14방문 기본과 60일·300방문 스트레스 조건을 분리한다. Playwright 두 context와 별도 동일 계정 탭으로 테스트한다. 정상 RTT 40ms와 지연 400ms·재접속을 분리한다. 현장 지표가 없으면 실험실 결과만 표기한다.

**남길 증거** — 두 화면 녹화, 비식별 네트워크 타임라인, React 커밋 비교, 지도 마커 생성·갱신 횟수, 실패를 재현하는 테스트. BE와 동일한 runId와 opId로 요청과 화면 반영을 연결한다. 시계가 다른 기기 간 시각을 그대로 빼지 않는다. 단일 테스트 러너의 단조 시계로 양쪽 완료를 관찰한다.

면접에서는 “두 명이 편집할 때 한 요청의 실패가 상대 편집까지 지우던 상황을 어떻게 재현하고 막았는가”를 중심으로 설명한다. 결과표에는 commit, 조건, n, 전후 p50·p95, 오류 건수, 메모리 증가량과 채택 여부를 남긴다. 실패한 최적화도 원인과 제거 이유를 기록한다.

## 6. 기존 FE에서 가져올 것과 고칠 것

2026-12-23에 [OnMaru-Frontend develop의 지도 협업 코드](https://github.com/YRootLab/OnMaru-Frontend/tree/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration)를 확인했다. 아래는 정적 코드 검토 결과다. 실제 브라우저에서 재현한 결과는 아직 없다. [설계 파일](../../../../planning/map-collab/planner-draft)의 v0.3와 [BE 8절](../../../../planning/map-collab/journey-planner-be.md)을 함께 사용한다.

| 현재 접점 | 발생 가능한 문제 | FE 수정과 BE 합의 |
|---|---|---|
| [MapCollabProvider 114~115행](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/MapCollabProvider.tsx#L114-L115) | BE는 변경분만 주는데 reducer가 전체 배열을 바꾼다. 지민 다음에 서연만 움직이면 지민이 사라질 수 있다 | memberId별 Map에 덮어쓰고 명시적 null 쌍·퇴장·만료만 제거. 서버는 최신 좌표를 한 번에 분리해 전송한다 |
| [CollabCursorsOverlay](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/CollabCursorsOverlay.tsx) | mousemove와 전체 ctx 의존. 모바일 터치 의미가 없고 업데이트마다 리스너를 다시 붙일 수 있다 | Kakao 좌표 변환과 CustomOverlay 재사용. 지도 ref와 안정적인 송신 함수에만 구독. 터치는 지도 탭 또는 장소 선택 순간만 표시하고 팬·핀치 중에는 숨긴다 |
| Provider 415~422행 | 100ms 제한 직후 mouseleave도 버려져 잔상이 남을 수 있다 | 지우기는 throttle 통과, 대기 중인 이동 취소. 일반 위치 10Hz, 포인터가 떠나면 즉시 null 쌍, 유실 시 3초 만료 |
| Provider 59~74행 | WELCOME에서 role을 MEMBER, online을 true로 조립한다 | 방 상세의 역할을 보존한다. 입장 후 멤버를 다시 조회하고 조회 중 수신한 PRESENCE를 재적용한다. 역할 확인 전 방장 메뉴를 감춘다 |
| [types.ts](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/types.ts)와 Provider 429행 | invite.id를 기대하나 BE DTO에는 없다 | ID는 과도기 선택 필드다. 없으면 철회 동작을 감춘다. 토큰을 ID로 대체하지 않는다 |
| [api.ts](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/collaboration/api.ts)와 Provider 197~255행 | 기존 재연결은 lastSeq 기반이다. 4010만 별도 종료하여 탭 교체 후 반복 접속할 수 있다 | 기존 지도 접속 유지. 플래너는 `?planner=1`로 접속하고 4000 교체와 4010 종료를 구분한다. 이전 세대의 onclose가 새 소켓을 비우지 못하게 연결 객체를 비교한다 |

### 상태를 누가 바꾸는가

| 상태 | 소유자와 키 | 갱신 조건 |
|---|---|---|
| 방과 회원 | 기존 RoomProvider의 roomId, memberId, roomSeq | 가입·퇴장·접속·핀 이벤트. 지도 핀 ID를 방문 ID로 쓰지 않는다 |
| 일정 | PlanStore의 planId, dayId, stopId와 버전 | HTTP로 읽은 확정 데이터. 주마다 읽은 revision과 dirty 여부 기록. React key는 stopId |
| 사용자 시점 | 탭마다 activeDayId, selectedStopId, weekStart, scrollAnchor, sheetState, viewport | 내 스크롤·탭·키보드·지도 선택. URL에는 planId와 dayId만 허용하고 초대 토큰은 가입 직후 제거한다 |
| 작업 중 입력 | 탭별 opId, 원본 값, 편집 초안, 임대 증명 | 낙관적 변경은 확정 데이터 위에 별도 표시. 민감한 입력과 임대 토큰은 로컬 영구 저장소·분석 이벤트에서 제외 |
| 협업 표시 | PresenceStore의 memberId별 좌표·포커스·수신 시각 | 커서 레이어와 참여자 목록만 구독한다. 상대의 좌표가 내 선택 날짜·줌·스크롤을 바꾸지 않는다 |

**S31에서 서연을 누른 경우**. 유효 임대가 있으면 ‘경기전 편집 중’, 없으면 VISIT·DRAG의 방문명, DAY·MAP의 ‘2일차 지도 보는 중’, 마지막으로 ‘접속 중’을 표시한다. 다른 날짜의 사용자는 참여자 목록에서 확인한다. 내가 직접 ‘보는 곳으로 이동’을 눌러야 해당 주를 읽고 행에 한 번 초점을 맞춘다. 상대가 이동해도 계속 따라가지 않는다. 대상이 사라지면 원래 시점을 유지하고 짧게 알린다. 읽기 중에는 임대를 잡지 않는다.

**포커스 전송**. 날짜 경계가 안정된 뒤 DAY, 지도를 눌렀을 때 MAP, 방문 선택 때 VISIT, 드래그 시작 때 원본 방문의 DRAG를 보낸다. 놓기 전의 가상 목적지에는 아직 그 방문이 없다. 취소하면 원본 VISIT, 확정 후 새 dayId와 VISIT를 전송한다. 탭 숨김·개인 대화·이탈 시 CLEAR를 보낸다. 문서가 보이고 포커스를 가진 탭만 5초마다 갱신한다. 실제 입력과 갱신은 payload의 refresh로 구별한다. 다른 기기에서 새 입력이 오면 이전 탭의 갱신은 서버가 무시한다. 키보드 포커스로도 동일하게 동작한다.

## 7. 구현 순서와 호출 예시

### 7.0 다시 열기와 초대 만료

- 웹과 모바일 S40 ‘내 플랜’에서 **함께 편집 중**을 먼저 보여 준다. 혼자 만든 여행도 포함한다. 사본을 저장하지 않았어도 제목·날짜·최근 수정 시각을 누르면 원본을 연다. 여행이 끝나면 ‘지난 여행’으로 분류하되 편집은 유지한다.
- 공동 원본은 변경마다 서버에 반영한다. ‘저장 중’ → ‘변경사항 반영됨’은 HTTP 확인 뒤 표시한다. 별도의 저장 버튼은 ‘개인 사본 저장’으로 구분한다. 사본 탭은 당시 일정과 일기용이다.
- 초대 화면에만 ‘이 링크는 72시간 동안 유효해요’와 한국 시간 만료 시각을 보여 준다. 새 사용자의 만료 링크는 재발급 안내, 기존 참여자는 로그인 후 원본 목록으로 이동한다. 초대 재발급과 참여자 제거는 별개 동작이다.
- 플래너용 방 상세와 가입은 `X-Onmaru-Planner: 1`을 사용한다. 방 expiresAt이 null이면 날짜 변환도 카운트다운도 하지 않는다. 초대·임대까지 무기한으로 해석하지 않는다. [BE 1.1절](../../../../planning/map-collab/journey-planner-be.md)의 배포 조건을 따른다.

### 7.1 최초 진입부터 첫 공동 편집까지

1. 로그인 후 `GET /api/v1/me/trip-plans` 또는 초대 가입으로 roomId를 확보한다. 새 여행은 여행 날짜와 제목을 먼저 입력받고 확인 시에만 방을 만든다. 방 생성 성공·초안 생성 실패 시 기존 방에서 이어간다.
2. 방 상세와 `findRoomPlan`을 읽는다. 초안 404라면 OWNER에게만 `createPlan`을 제공한다. MEMBER는 대기하고 PLAN_HEAD나 변경 알림에서 planId를 발견하면 재조회한다. 화면의 빈 일정과 서버의 초안 미생성을 구별한다.
3. 소켓에 리스너를 등록하고 WELCOME과 PLAN_READY를 기다린다. 준비 성공 후 `readPlan`과 `listLeases`를 병렬 호출한다. 5초간 READY가 없으면 읽기 전용으로 안내한다. `lastSeq`, `planRevision`, 페이지 조회용 `cursor`와 지도 포인터는 서로 다른 값이다.
4. 전체 summary에서 선택 일자를 정한다. URL의 유효 dayId → 여행 중이면 한국 기준 오늘 → 첫날 순이다. 처음 연 주만 렌더하고 경계에서 다음 주를 미리 읽는다. 이전 주는 summary에서 해당 주 첫 dayId를 찾아 anchorDayId로 조회한다.
5. 7→8일차로 스크롤하면 밑줄과 경로 강조만 바꾼다. 탭으로 8일차를 선택한 경우에만 지도 맞춤을 실행한다. 로딩 중에는 기존 목록을 유지한다. 네트워크 실패는 경계에서 재시도한다. 이동할 주를 읽기 전에는 그곳으로 드롭하지 않는다.

### 7.2 변경 유실 방지

`head`는 알림으로 인지한 최고 버전, `covered`는 변경 목록을 끊김 없이 확인한 마지막 버전이다. 각 주의 `loadedAt`은 실제 그 주를 읽은 버전이다. 세 값을 분리해야 2주차를 보고 있을 때 1주차 데이터가 사라지지 않는다.

- 41에서 43이 먼저 오면 `listChanges(after=41)`를 한 번 시작한다. hasMore이면 throughRevision으로 이어 읽는다. 날짜별 최신 변경 번호를 기록하고 metaChanged면 전체 summary를 무효화한다. 새 알림은 목표 head만 높인다.
- 현재 보고 있는 주와 드래그 양쪽 날짜를 다시 읽는다. 미조회 주는 dirty로 남긴다. 해당 주가 필요해질 때 한 번 갱신한다. 새 페이지가 45라 해도 아직 확인하지 않은 44~45의 다른 주 변경을 건너뛰지 않는다.
- `PAGE_STALE`은 오래된 페이지 커서를 버리고 dayId로 재조회한다. `RESYNC_REQUIRED`는 기존 페이지 캐시를 무효화하고 최신 summary와 현재 주를 함께 받은 뒤 그 응답 버전을 새 covered로 잡는다. 늦게 도착한 이전 연결 응답은 폐기한다.
- 내 HTTP 영수증보다 새 조회가 먼저 오면 기존 stopId 또는 opId의 알림으로 동일 변경을 두 번 그리지 않는다. 새 방문의 clientId 대응을 모르면 임시 행을 별도 ‘추가 확인 중’ 상태로 접고 영수증을 같은 키로 회수한다. 결과가 확정될 때까지 중복 저장을 막는다.

### 7.3 FE·BE가 함께 실행할 시나리오

[examples.json](../../../../planning/map-collab/planner-draft/examples.json)의 C1.before를 초기 응답으로 사용하고, preview.response를 미리보기로 보여 준다. C1.request를 확정하면 C1.response와 ws의 PLAN_CHANGED를 순서 바꿔 전달한다. 재조회는 C1.after로 바꾼다. C2·C3는 매번 초기화한다. 샘플 ID는 테스트 전용이다.

| 케이스 | 실제 조작과 장애 주입 | 통과 조건 |
|---|---|---|
| C7 커서 변경분 | A 좌표 수신 → B만 이동 → A 퇴장. 이동 직후 50ms 안에 포인터가 나가는 경우도 실행 | B만 움직일 때 A 유지, A가 나가면 A만 삭제. 누락 시 3초 안에 제거. 방문 행 재렌더 0회 |
| C8 날짜 독립성 | A는 1일차, B는 8일차. B가 방문 선택 후 A가 같은 장소를 다른 날에 추가 | A의 달력·지도 중심 불변. 두 stopId가 달라야 한다. B가 직접 눌러야 A의 날짜로 이동 |
| C9 독립·동일 일자 쓰기 | 같은 baseRevision으로 서로 다른 날에 추가, 초기화 후 같은 빈 날에 동시 추가 | 전자는 둘 다 확정, 후자는 1건 성공과 409 한 건. 새 이웃·시각 확인 후 새 키로 추가 |
| C10 기간 변경 | 1월 16~17일을 23~24일로 이동한 경우와 16일로 단축한 경우를 별도 실행 | shift는 두 dayId와 방문 유지. resize는 17일 삭제 확인 필요. 확인 도중 상대가 편집하면 삭제 거절 |
| C11 미리보기 경합 | 둘째 날로 이동 미리보기를 띄운 직후 B가 남부시장을 20분 연장 | 미리보기는 버전 증가 0회. 확정은 409, 재검토에 11:10~12:10 표시 |
| C12 새 탭·재접속 | 같은 회원이 네 번째 탭을 열고 다른 탭을 닫는다. 이전 연결의 종료 콜백을 지연한다 | 계정 1명, 연결 최대 3개. 교체된 탭의 재접속 반복 0건. 새 탭에 이전 임대 증명 전송 금지 |
| C13 초대 만료 | 초대 발급 후 72시간 정각에 미가입자와 기존 참여자가 접속하고, 90일 뒤 재로그인 | 신규 가입만 거절. 기존 회원은 사본 저장 없이 같은 planId·dayId 재편집 가능. 지도 전용 방만 만료 |
| C13a 권한 회수 | 저장 응답 유실 후 원본 권한을 잃고 동일 키로 재시도 | 본인 보관 영수증만 재생. 원본 편집·구독 중단, 타인의 사본 노출 0건 |
| C14 추천·메모 | 추천 3곳 중 2곳만 선택하고 하나를 유효하지 않은 장소로 바꾼다 | 전체 실패 후 입력 보존. 수정 후 2곳만 추가하고 팀 화면에 개인 대화·선택하지 않은 후보 노출 0건 |
| C15 긴 여행 | 60일·300방문, 앞쪽 원격 삽입과 56→57일차 이동, 마지막 날 빈 일정 | 보고 있던 행의 위치 유지. 최종 주 4일 표시. 저장본과 전체 요약에 누락 없음 |
| C16 미정값 | 위치 없는 직접 장소 0원과 비용 미입력 방문을 추가하고 이동 시간을 미정으로 둔다 | 입력 1곳, 합계 0원, 이동 미정 1구간. 임의 0분 계산·경로 연결·자동 알림 없음 |

## 8. 두 팀이 결정할 항목과 작업 분담

다음은 협의용 기본안이다. 제품 결정과 구현 완료를 구분한다.

| 결정할 질문 | 권장안 | FE가 준비할 것 | BE가 보장할 것 |
|---|---|---|---|
| 하루를 누가 바꾸나 | 개인별 선택, 공동 일정 하나 | 선택 출처와 스크롤 복구, 화면 공유는 명시적 이동만 | dayId 안정성, 주 단위 조회, 포커스와 쓰기 분리 |
| 시간은 고정인가 | 명시적 고정과 자동 계산 구분. 바뀌는 시각은 제출 전 안내 | 고정 표시·미정 구간·시각 차이·취소 | 미리보기와 쓰기의 계산 함수 공유, 24시 초과 거절 |
| 편집 중인 장소를 옮겨도 되나 | 상세·메모는 임대, 드래그는 놓을 때 버전 검증 | 편집 중 이름, 임대 만료 시 초안 복사 | 30초 임대와 서버 시각, 영향받은 방문 검사 |
| 기간 단축·복원·삭제는 어디까지 허용하나 | 기간 단축은 OWNER 확인. 최초 추천 복원은 보류 | 영향 날짜·방문·메모 수 제시. S35 복원 버튼 숨김 | 변경 기록 조회와 기준본 복원을 분리. 재승인 없는 삭제 0건 |
| 저장은 누구에게 남나 | 공동 원본 편집 기한 없음, 초대만 72시간 | 편집 가능한 원본과 보관 시점 구분, 팀 메모 포함 고지 | 회원만 원본 편집, 본인만 사본 읽기, 동시 교체 충돌 처리 |
| 출시 규모는 어디까지인가 | 1~60일·300방문 제안. 20명은 기존 방 상한 | 긴 여행·언어별 줄바꿈·빈 날·키보드 이동 | 서버 상한·오류 코드·부하 실험 결과로 상한 재검토 |
| 출시를 미룰 기능은 무엇인가 | 기본 일정 복원, 푸시, 보관본 재편집, 일기 과금 정책 승인 전 숨김 | 불가능한 동작을 성공으로 표시하지 않는다 | 미지원 기능과 별도 계약 명시. 보관본 읽기는 계속 제공 |

**개발 순서**

1. 계약과 목업을 먼저 맞춘다. FE는 readPlan·previewPlan·editPlan·409용 모의 응답과 두 탭 재현 페이지를 만든다. BE는 공통 시드와 시간 계산기, 잠금·중복 요청 통합 테스트를 준비한다. 같은 C1~3 결과가 첫 합류 조건이다.
2. 방 입장부터 저장까지 얇게 연결한다. 초대·빈 일정·방문 추가·날짜 이동·검토·개인 보관을 두 브라우저에서 끝낸다. 성공 후 창을 모두 닫고 저장본을 다시 연다.
3. 커서·포커스·임대와 네트워크 단절을 연결한다. C4~5·C7~13을 통과하고 구버전 지도 사용자가 같은 방에 있어도 기존 핀이 유지되는지 확인한다.
4. 장기 일정과 온이·온기·PDF를 붙인다. C6·C14~16을 실행하고 아래 실험에서 정합성이 깨진 최적화는 채택하지 않는다.

## 9. 포트폴리오에서 같은 문제를 각자 증명하는 법

| 공동 실험 | FE가 보여 줄 근거 | BE가 보여 줄 근거 | 두 팀의 합격 기준 |
|---|---|---|---|
| 참여자 20명 중 1명이 지도 조작과 일정 편집을 병행 | 전체 구독과 커서 전용 구독의 Profiler 커밋·프레임 p95, 좌표 지움 누락 수 | 입력·병합·실제 전송 수, 바이트, 연결별 큐 깊이와 커밋→발행 p95 | 20명 × 10Hz × 60초의 12,000건은 입력 계획량이다. 실제 수신 수 별기. 편집 이벤트 유실 0, 커서 때문에 방문 행 커밋 0 |
| 두 사람이 날짜 사이로 이동 | 낙관적 행 반영 시간, 충돌 후 입력 보존, 최종 순서 비교 영상 | 동일 날짜와 독립 날짜별 성공·409·잠금 대기 p95, 동일 opId 20회 후 DB 행 수 | 같은 키로 사용자 동작 1회, 제3자의 변경 유실 0건. C1~3 결과 일치 |
| 60일에서 7일만 먼저 읽기 | 첫 목록·지도 준비 시간, 전송량, LCP, 스크롤 점프 | 전체 조회와 7일 조회의 SQL 수, 반환 행·응답 바이트, 실행 계획과 p95 | 총계와 전체 보관본 일치. 날짜 이동이 잦아 늘어난 요청 수도 함께 공개 |
| 연결 복구 | 유실 주입부터 화면 수렴까지, 중복 토스트·잔상 수 | 미발행 이벤트 최고 대기, 재전송·전체 재조회 비율 | C3/C12 통과 후 정상·지연·오프라인을 따로 보고한다 |

한 번의 실험에는 가설 하나만 둔다. 예를 들어 커서 병합의 효과를 볼 때 FE 구독 방식은 고정한다. 개인별 결과표는 `commit / 환경 / 시드 / 표본 수 / 기준값 / 변경값 / 실패 수 / 비용 / 채택 이유`로 남긴다. 공동 시연은 두 브라우저가 같은 opId를 어떻게 다뤘는지 한 화면에 보여 준다. FE는 사용자의 계획을 보존한 과정을, BE는 한 요청의 DB 변경이 한 번만 남는 근거를 담당한다. SQL 실험 수치를 브라우저 처리량으로 소개하지 않는다.

<a id="viewport-fe"></a>

## 10. 지도에서 둘째 날에 갈 곳을 찾고 비용까지 확인하기

**사용자가 얻는 결과**. 남부시장을 둘러본 뒤 갈 만한 한옥을 찾는다. 지도를 움직일 때마다 보고 있던 일정과 동료의 위치가 사라지지 않는다. 장소를 담기 전에 도착 시각과 비용을 확인하고, 담은 후에는 같은 장소를 다시 검색하지 않아도 된다. [BE 공간 조회와 비교 실험](../../../../planning/map-collab/journey-planner-be.md#viewport-be)은 이 흐름의 조회 비용을 줄이는 작업이다.

### 10.1 기존 화면에 넣을 동작

| 흐름 | 웹 | 모바일 |
|---|---|---|
| S01A → S01D | 2일차를 선택하고 지도 우측 상단 도구에서 ‘주변 장소’를 연다. 왼쪽 일정은 유지한다. | 시트를 내린 높이를 기억한다. 지도 도구 한 곳에서만 연다. |
| S01D → S01E | 묶음은 개수, 개별 장소는 이름을 보여 준다. 선택한 장소만 상세와 ‘2일차에 담기’를 연다. | 화면을 가리는 시트·헤더를 제외한 영역에 선택 장소가 들어오도록 한다. 장소를 탭하면 기존 시트를 상세로 바꾼다. |
| S01E → S02~07C | 남부시장 다음에 넣었을 때 출발·도착·체류·지출 차이를 보여 준다. 동료가 시간을 고치면 확정 전에 재검토한다. | 뒤로 가면 지도 중심·줌·필터·선택 날짜·스크롤을 복원한다. 확정 후 새 방문으로 이동하고 실행 취소를 제공한다. |
| S01B | 온기를 켜면 기존 경로가 읽히는 농도로 표시하고 집계 지역·기준일을 남긴다. | ‘지도를 축소하면 주변 온기가 더 잘 보여요’를 한 번 안내한다. 강제로 줌을 바꾸지 않는다. |

**일정과 겹치는 핀**. 공개 장소의 키는 `placeId`, 방문 키는 `stopId`, 동료는 회원 ID다. 같은 장소가 이미 일정에 있으면 일정 번호를 위에 두고 상세에서 ‘이미 1일차에 방문 · 2일차에도 담기’를 선택할 수 있게 한다. 경로와 커서는 공개 마커 60개 제한에 포함하지 않는다. H3는 집계 방법이므로 일반 화면에 육각형을 추가할 필요가 없다.

**비용 요약과 필터 제안**. 웹에서는 선택한 날의 기존 요약 줄, 모바일에서는 시트를 올렸을 때 같은 줄을 쓴다. 예를 들어 ‘2일차 · 10,000원 / 30,000원 · 1곳 미입력’을 누르면 ‘입력 기준 20,000원 남음’과 전체·입력 완료·미입력 필터를 연다. 초과 시 ‘5,000원 초과’로 쓴다. 모바일에 별도 고정 패널을 두지 않는다.

- 처음에는 해당 탭에서만 `(planId,dayId)`별로 가정한 하루 한도를 둔다. 한도가 없으면 입력 합계와 입력한 곳 수만 보여 준다. 로그아웃·권한 회수 때 지운다. 공유 지출은 현재 날짜의 확정 방문에서 계산하고, 미리보기 금액은 별도로 표시한다. `costKrw = 0`은 입력 1건, `null`은 미입력이다. 하루 데이터가 덜 왔으면 계산 중으로 둔다.
- 필터는 비용 상세의 방문 목록에만 적용한다. 비용 미입력, 위치 미정 방문도 여기서 수정할 수 있다. 경로 순번과 전체 합계는 유지한다. 공동 편집으로 방문이 이동하면 원래 날과 새 날을 함께 갱신한다.
- 현재 지도 정보 API에는 방문 예상 가격이 없다. ‘잔액 안에서 갈 수 있는 주변 장소’는 보류한다. 이후 1인 기준 가격·통화·출처·기준일·미상 규칙이 합의되면 BE가 공개 가격 구간과 미상 포함 여부를 집계 전에 적용한다. 사용자 잔액과 planId를 공개 조회에 보내지 않는다.

### 10.2 기존 코드에서 먼저 고칠 세 곳

| 확인한 코드 | 관찰 | 바꿀 동작 |
|---|---|---|
| [렌더 모드](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/domain/viewportRenderMode.ts)와 [조회 함수](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/services/infoMap.service.ts#L86-L150) | FE는 6까지 개별 장소를 원하고 BE는 6부터 묶는다. preferPlaces이면 5·6을 4로 요청하고, 계속 묶이면 4분할을 두 번 반복한다. | 실제 레벨을 그대로 보낸다. 응답의 renderMode와 각 item.type을 따른다. 한 번 멈출 때 최초 조회 최대 1건. 묶음을 눌렀을 때만 다음 범위를 조회한다. |
| [이동 임계값](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/domain/viewportRefreshPolicy.ts)과 [재사용 조건](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/hooks/useInfoMapData.ts#L15-L64) | 줌 변화가 없으면 최소 1,200m 이동이 필요해 확대 상태에서 화면 밖으로 나가도 조회가 늦을 수 있다. 각 변 25% 확장 후 받은 폭의 20%씩을 빼면 유효 폭이 원래의 90%다. | 150ms 안정화 후 실제 보이는 범위와 수신 범위를 비교한다. 같은 요청 중복 제거와 포함 범위 재사용을 따로 검사한다. |
| [마커 갱신](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/components/ViewportOverlays.tsx#L180-L246) | 같은 키의 중심이 바뀌면 내용과 클릭 동작은 갱신하지만 해당 분기에 위치 갱신이 없다. | 좌표가 바뀌면 setPosition으로 옮긴다. 동일 키·동일 표시 내용은 그대로 두고 사라진 키만 제거한다. 선택한 장소 상세는 별도 상태로 유지한다. |

**호출 수 재현**. [고정 버전 실험](../../../../planning/map-collab/planner-draft/viewport_probe.mjs)은 FE 소스의 체크섬을 확인한 뒤 네트워크와 분류 정규화만 모의 함수로 교체한다. Node 22.20.0에서 아래와 같이 실행했다. 로컬 FE 저장소에 해당 커밋이 있어야 한다.

```sh
probe=$(mktemp)
git -C "$FE_REPO" show 50e7993c28317af464d5b7db3c1f9cb35bbca8fb:src/features/map/services/infoMap.service.ts > "$probe"
node docs/planning/map-collab/planner-draft/viewport_probe.mjs "$probe"
rm -f "$probe"
```

| 응답 조건 | 레벨 5 | 레벨 6 | 레벨 7 |
|---|---:|---:|---:|
| 첫 응답 PLACE | 1 | 1 | 1 |
| 모든 단계가 같은 스냅샷의 CLUSTER | 21 | 21 | 1 |
| 변경 후 목표, 정상 요청 기준 | ≤1 | ≤1 | ≤1 |

21회는 최초 1회와 하위 4회, 16회의 합이다. 빈 items로 분기만 재현했다. 클라이언트 내부 재시도와 운영 지연 시간은 측정하지 않았다. 변경 후에는 FE 테스트에서 동일 목을 새 함수에 주입해 목표를 확인한다. 단순히 호출 수를 줄이면서 개별 장소에 도달할 길을 없애지 않도록 C18을 함께 통과시킨다.

### 10.3 조회 상태와 실시간 편집을 분리하는 규칙

1. **조회 시작**. 지도 이동 종료, 줌·분류·지역·언어 변경, 명시적 재시도만 조회를 예약한다. 시트 애니메이션은 끝난 뒤 한 번만 평가한다. 스크롤에 따른 날짜 변경, 커서 수신, 비용 필터 조작은 요청을 만들지 않는다. 날짜 탭으로 지도가 실제 이동할 때는 최종 범위만 평가한다.
2. **범위 재사용**. 첫 적용은 실제 보이는 bbox로 정확히 1회 조회한다. 후속 실험에서만 저밀도 PLACE 화면에 각 변 25% 확장을 허용한다. 같은 스냅샷·분류·지역·언어·레벨·limit, COMPLETE, PLACE이며 받은 범위에서 각 변 10%를 제외한 구역에 새 화면이 포함될 때만 좌표로 잘라 재사용한다. 유효 폭은 120%다. 화면 가장자리에서 잘린 범위는 실제 servedBbox를 쓴다. 같은 범위의 중복 요청은 병합한다.
3. **개수 표시**. 확장 범위에서 묶음이 오면 묶음의 위치만으로 실제 화면 안 장소 수를 알 수 없다. 전체 건수를 숨기고 다음 이동부터 정확한 범위로 요청한다. PARTIAL은 ‘일부만 표시’, STALE은 ‘이전 정보’로 안내한다. [최근 장소 500개 보관소](https://github.com/YRootLab/OnMaru-Frontend/blob/50e7993c28317af464d5b7db3c1f9cb35bbca8fb/src/features/map/application/mergePlaceViewportItems.ts)는 상세 재방문에만 활용하고 이번 응답의 항목과 섞지 않는다.
4. **경합 처리**. 입력이 바뀌는 즉시 세대 번호를 증가시키고 이전 대기를 취소한다. 캐시 사용으로 조기 종료하는 경우도 같다. 성공·오류·로딩 해제 모두 현재 세대와 요청 키가 맞을 때만 반영한다. 키는 조회 범위, 레벨, 필터, 언어, limit, snapshotId를 포함한다. 현재 조회 함수는 snapshotId를 전송하지 않는다. [BE 9.1절](../../../../planning/map-collab/journey-planner-be.md#viewport-be)의 공개본 만료 테스트를 통과한 뒤 연속 조회에 ID를 붙인다. SNAPSHOT_EXPIRED는 이전 결과를 비우고 최신본으로 1회 복구한다. 중단과 409를 일반 재시도에 포함하지 않는다. 네트워크 재시도는 한 계층에서만 담당하고 최초 요청과 별도 집계한다.
5. **좁혀 보기**. 묶음은 bounds 또는 targetZoomLevel로 이동한다. 이미 최대 확대이거나 같은 위치가 겹치면 `/api/v1/map/info/places`에 같은 분류·지역·언어·공개본과 작은 유효 bbox를 보내 ‘이 주변 장소’를 cursor로 읽는다. 같은 사각형 속 다른 셀의 장소도 포함될 수 있으므로 특정 묶음의 정확한 명단으로 표기하지 않는다.
6. **플랜 반영**. 담기를 누른 시점의 dayId와 이웃을 고정한다. 새 미리보기를 열면 이전 preview 결과를 폐기한다. 편집 요청을 보낸 후에 화면을 닫아도 처리 결과를 opId로 확인한다. 지도 조회 실패로 성공한 일정 변경을 되돌리지 않는다.

### 10.4 FE·BE 공동 인수 테스트와 포트폴리오

| 번호 | 재생할 상황 | 합격 조건 |
|---|---|---|
| C17 | 레벨 6에서 한옥 → 카페 → 한옥, 응답은 역순 도착 | 마지막 필터와 범위만 반영. 첫 요청의 오류·로딩 잔상 0 |
| C18 | 61곳 밀집, 같은 좌표 2곳, 같은 셀 중심 이동 | 최초 자동 조회 ≤1회, 공개 항목 ≤60개. 확대 반복 없이 두 장소 각각 선택 가능. 중심·개수·클릭 영역 일치 |
| C19 | 화면 폭 5%씩 20번 이동, 확대 상태에서 1,200m 미만 이동으로 수신 범위 이탈 | 범위 밖에서는 조회. COMPLETE인 원 좌표의 화면 내 집합과 기준 집합 일치. 부분 집계로 전체 건수 추정 0 |
| C20 | 장소 0원·10,000원·미입력, 한도 30,000원. 동료가 10,000원 방문을 다른 날로 이동 | 최초 입력 2/3곳, 잔액 20,000원. 이동 후 입력 1/2곳, 잔액 30,000원. 같은 지도 범위 재조회 0 |
| C21 | 공개본 교체 직후 409와 둘째 날 편집 409를 동시에 주입 | 지도는 새 공개본으로 한 번만 복구. 일정은 입력을 보존해 재검토. 자동 확정 0 |
| C22 | 두 브라우저에서 A는 지도 이동, B는 커서 이동·장소 추가, A는 온기 전환 | 서로의 지도 중심 유지. 커서로 인한 공개 조회 0, 중복 방문 0, 온기 실패 시 일정 편집 가능 |

**시연과 측정**. 개발용 표시창은 별도 플래그로 켠다. 현재 레벨, 실제 응답 모드, 요청·취소·폐기 수, 표시한 장소·묶음 수, 마커 생성·이동·제거 수만 보여 준다. 화면 녹화에서 지도 조작 종료부터 최신 마커를 반영한 다음 프레임까지의 p50/p95와 React Profiler의 일정 목록 커밋 수를 기록한다. 최초 진입 LCP와 반복 이동의 지연 시간을 분리한다. 실험 순서는 기존 FE + A → 요청 수정 FE + A → 같은 FE + B/C다. 같은 경로·기기·네트워크에서 요청 억제 효과와 집계 변경 효과를 구분하고, 사용자가 특정 장소를 담기까지 걸린 시간과 탭 수도 함께 비교한다.



## 부록 BE · 여행 플래너 BE 상세 설계와 FE 연동 규약

2026-12-23 · [#1003](https://github.com/YRootLab/OnMaru-backend/issues/1003) · [Figma 144:2](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=144-2) · [FE 기획 C1~C27](../../../../planning/map-collab/journey-planner-fe.md)

**설계 기준안 v0.3**. 기존 방 하나에 공동 초안 하나를 둔다. 여행 일정의 모든 쓰기는 Spring REST에서 처리한다. 기존 방 WebSocket은 커서·접속 상태와 변경 알림에 재사용한다. 한 번 만든 공동 플랜은 72시간이 지나도 편집할 수 있다. 플래너의 초대 링크는 발급 후 72시간 동안만 쓴다. 내 플랜에 저장한 개인 사본은 독립적으로 읽는다.

| 찾는 자료 | 사용 방법 |
|---|---|
| [기존 방 OpenAPI](../../../../contracts/openapi/map-collab.openapi.yaml) · [기존 WS v1](../../../../contracts/schemas/map-collab-ws-message.schema.json) | 방 생성·초대·가입·핀·커서. MAP 기존 경로와 DTO 유지. PLANNER 방 응답 확장은 1.1절 참고 |
| [플래너 OpenAPI 3.1](../../../../planning/map-collab/planner-draft/planner.openapi.yaml) | 신규 18개 operation의 path, header, body, 필수·nullable, 응답 예시. FE 목업에 사용. 실제 서버에는 미등록 |
| [WS 확장 스키마](../../../../planning/map-collab/planner-draft/planner.ws.schema.json) · [C1~C3 예시](../../../../planning/map-collab/planner-draft/examples.json) | 협상한 연결에서 서버 5종·클라이언트 1종. 정상·충돌·재시도를 서로 독립된 테스트로 재생 |
| [PostgreSQL 모델](../../../../planning/map-collab/planner-draft/model.sql) · [제약 테스트](../../../../planning/map-collab/planner-draft/check.sql) | 제안 테이블 13개와 제약·인덱스. 격리 DB 검증용. Flyway와 운영 계약은 변경하지 않음 |

이 문서는 [이전 제안](../../../../planning/map-collab/multi-day-visits-and-plan-export.md)의 PLAN-01~07을 구체화한다. 이전 안의 expectedSeq 저장 조건, 임대 토큰, 성공 응답, 메모 별도 명령 형식은 아래로 대체한다. 기계 판독 파일이 필드와 타입 기준이고 본문은 여러 필드 사이의 규칙을 정한다. 승인 전까지 기존 API와 [DB 정본](../../../../database/schema.md)은 유지한다.

**개발 전 우선 확인** · 8절에서 화면별 추가 규칙과 미지원 기능을 확인한다. FE 6~9절의 협의안과 묶어 검토한다.

<a id="planner-engine"></a>

## 핵심 설계 · 예약을 지키면서 일정을 다시 짜는 방법

**개발 목표는 “한옥마을을 어디에 넣으면 예약을 지킬 수 있지?”에 답하는 것이다.** 수동 이동, 지도마루에서 담기, 온이 추천을 모두 같은 시간 계산과 편집 검증으로 연결한다. 동료가 중간에 체류 시간을 늘려도 예약은 보존하고 대안을 제시한다. [FE 화면·공동 검증](../../../../planning/map-collab/journey-planner-fe.md#planner-experience)과 [C23 목업](../../../../planning/map-collab/planner-draft/schedule-c23.json)을 처음부터 함께 사용한다.

v0.3의 18개 API와 13개 테이블을 이용하는 제안이다. 아래 계산기는 독립 실험이고 Spring·React 구현과 정책 승인은 남아 있다. 지도 공간 조회 실험은 [부록 성격의 9절](#viewport-be)에 분리했다.

### 1단계 · 하루를 계산 가능한 입력으로 만들기

`dayId`마다 순서가 있는 방문과 인접한 두 방문 사이의 이동을 한 번에 읽는다. 시작 고정값, 체류, 이동 시간, 비용이 원본이다. 도착·출발·대기·일별 합계와 추천 위치는 파생값이다. 날짜별 추천이나 드래그 시도마다 DB 행을 만들지 않는다. 초안의 `fixedStartMin`은 사용자가 정한 약속 시각이다. 업체 예약의 진위나 영업 여부는 보장하지 않는다.

- 순방향 계산은 첫 고정 시각 또는 10시부터 시작한다. 직전 종료와 이동의 합이 다음 고정 시작보다 빠르면 차이는 대기다. 늦으면 그 방문과 지각한 분을 반환한다. 종료 24시는 허용하고 다음 날로 자동 이월하지 않는다.
- 미정 이동이 끼면 다음 고정 시작 전까지 시각을 미정으로 둔다. 고정 방문에서 다시 계산해도 앞 구간의 정시 도착 여부와 하루 총 대기는 미정이다. 확인된 0분과 구분한다. 미정인 일정을 저장할 수 있어도 추천 결과에서 ‘예약에 맞음’으로 분류하지 않는다.
- 후보를 만드는 동안 다른 날로 옮길 방문은 원본에서 가상으로 한 번 빼고, 새로 이웃이 된 두 장소의 이동도 확인한다. 같은 날이면 제거 후의 순서에서 탐색한다. 원래 자리와 같은 후보는 제외한다. 비용·팀 메모·방문 ID는 그대로 가져간다.

### 2단계 · 가능한 자리를 빠르게 찾기

가장 단순한 기준 구현은 빈칸마다 장소를 삽입해 그날을 처음부터 계산한다. 비교할 구현은 날짜별로 앞에서 한 번, 뒤에서 한 번 훑어 각 방문이 **가장 늦게 시작해도 되는 시각**을 구한다. 사용자가 고른 체류와 방향별 이동 시간이 알려진 자유 시작 방문 한 곳이 대상이다.

```text
마지막 방문의 시작 한계 = 1440 − 마지막 체류
방문 i의 시작 한계      = 다음 방문의 최종 허용 시작 − 다음까지 이동 − 현재 체류
최종 허용 시작           = 고정 방문이면 고정 시각, 나머지는 시작 한계
후보 시작               = 앞 방문 종료 + 들어오는 이동   (맨 앞은 600)
후보 종료 한계          = 뒷 방문 최종 허용 시작 − 나가는 이동   (맨 끝은 1440)
여유                    = 후보 종료 한계 − 후보 시작 − 후보 체류
```

고정 시각이 시작 한계를 넘거나 기존 순방향 계산이 실패하면 먼저 원본 충돌을 표시한다. 여유가 0이면 정각 도착이다. 음수면 해당 자리를 제외한다. 삽입 위치의 앞뒤 방문을 잇던 직행 이동은 새 두 구간으로 교체한다. **후보별 여유는 뒤 일정 전부를 지킬 수 있는 한계**다. 실제 첫 지각 대상과 지각 시간은 선택 위치를 순방향으로 재계산해 안내한다.

시간표가 확정된 n개 방문과 k개 후보에 대해 매번 다시 계산하는 상한 O(nk)를 사전 계산 O(n)과 후보 판정 O(k)로 줄이는 가설이다. 외부 이동 시간 탐색, 권한 검증과 최종 결과 조립 비용은 별도다. FE가 기존 방문 시각의 변동 개수로 순위를 매길 때는 통과한 후보마다 다시 순방향으로 계산한다. 가능한 자리가 많으면 전체 정렬까지의 비용은 여전히 커질 수 있다. 미정 구간·고정된 신규 방문·여러 장소 묶음은 일반 계산 경로를 쓴다.

**이동 시간은 어디서 얻는가.** 1차는 본인이 확인한 수동 입력과 동일 방향·동일 장소 쌍·같은 수단의 유효한 기존 구간만 쓴다. 역방향을 복사하거나 직선거리로 분을 확정하지 않는다. 두 구간을 모르면 ‘이동 시간 확인 필요’로 남긴다. 여행 전체 자동 추천은 이동 시간 출처와 호출 예산을 합의한 후에만 활성화한다. 계산 실험은 모든 후보의 이동 시간을 합성해 제공했다.

### 3단계 · 선택한 위치의 변경만 미리보기

| 입력 | 다시 계산하는 범위 | 그대로 두는 부분 |
|---|---|---|
| 체류·구간 시간 수정 | 해당 날짜에서 첫 변경부터 뒤의 시각·대기와 합계. 최초 구현은 하루 전체를 계산한다 | 다른 날짜의 시간표 |
| 하루 안에서 순서 변경 | 두 위치 주변의 끊어진 구간과 바뀐 순서. 시작·종료 및 임대 영향은 하루 기준으로 검사 | 같은 방향으로 유지된 인접 구간 |
| 7일차 → 8일차 이동 | 원본·대상 두 날짜를 같은 스냅샷에서 읽고 두 주의 합계를 갱신 | 나머지 날짜의 계산 결과 |
| 비용만 변경 / 메모만 변경 | 비용은 해당 날짜 금액·입력 수, 메모는 해당 방문 본문과 검토 버전 | 시각 계산과 경로. 메모는 dayVersion이 그대로여도 상세를 무효화한다 |
| 기간 변경 | 보존·삭제·신규 날짜와 주 경계, 팔레트 순서. 삭제 전 영향 검토 | 유지한 dayId와 방문의 관계 |

`previewPlan`과 `editPlan`은 동일한 순수 계산 함수를 부른다. 미리보기는 읽기 전용, 확정은 4.1절의 잠금·버전·임대 재검사 뒤 계산한다. 처음에는 두 날짜까지 통째로 다시 계산하는 방식을 기준으로 삼는다. 부분 계산을 추가할 때는 이후 방문과 구간이 동일하고 다음 고정 방문의 도착 가능성·대기 차이까지 처리한 뒤에만 시각 전파를 멈춘다. 순번·합계·버전 반영을 생략하지 않는다.

현재 계약에서는 FE가 읽은 날짜 안에서 후보를 좁히고 **선택한 하나만** preview로 보낸다. 전체 여행을 훑으려고 `/preview`를 359번 호출하지 않는다. 전 기간 검색은 후속 제안이다. 필요할 때만 서버가 한 스냅샷에서 후보를 비교해 상위 세 곳의 dayId·anchor·입력 가정·atRevision을 반환하는 읽기 API를 별도 검토한다. 현재 OpenAPI에는 포함하지 않는다.

### 4단계 · 동료가 바꾼 일정과 내 의도를 함께 보존하기

C23은 C1과 독립인 예제다. 둘째 날 12:20~13:00 다도 체험이 있고 한옥마을의 체류는 60분이다. 모의 이동 시간은 시장→다도 10분, 시장→마을 10분, 마을→다도 20분, 다도→마을 10분이다.

| 단계 | FE가 보낸 요청과 서버 판단 | DB에서 확인할 조건 |
|---|---|---|
| `before → preview` | R41에서 남부시장 10:40 종료. 마을 10:50~11:50, 다도 장소에 12:10 도착. 10분 여유 | preview 200. 쓰기·이력 0건 |
| `remote → stale` | B의 시장 체류 60→80분 확정으로 R42, 둘째 날 v3→4. A가 옛 preview의 명령을 확정하면 409 DAY_VERSION_CONFLICT | B 변경 유지. A의 첫날 방문 삭제 0건 |
| `conflict` | 최신 버전으로 같은 자리 재검토. 11:10~12:10 관람 뒤 12:30 도착. 422 INVALID_SCHEDULE | A의 변경·이벤트 0건. 동료가 늘린 20분 보존 |
| `alternative` | 다도 다음을 새 opId로 미리보기. 마을 13:10~14:10. 승인하면 이 명령을 그대로 확정 | 중간 추가 변경이 없으면 R43. 같은 요청 재전송 시 같은 영수증, 양쪽 일자 각 +1, 이벤트 1건 |

422의 `details` 확장 제안은 `reason=FIXED_START`, `stopId`, `earliestMin=750`, `deadlineMin=740`, `lateByMin=10`이다. 기존 Error가 허용하는 선택 필드다. 고정 시각을 풀지 않고 이 정보를 보여 준다. 필드가 빠지면 시간을 추측하지 않고 해당 날짜를 다시 연다. 오래된 버전에 시간 계산 오류가 겹치면 버전 충돌을 먼저 해결한다.

커밋 전 권한·임대·관련 날짜 버전을 다시 확인한다. 다른 날의 독립 변경은 허용하되 검토와 보관에는 여행 전체 버전을 쓴다. 접속자는 1개의 플랜 방을 구독한다. 날짜 탭 이동은 개인 상태다. 확정된 하나의 변경에서 두 dayId를 함께 발행한다. 한쪽만 읽힌 중간 상태를 상대에게 완료로 보여주지 않는다.

### 5단계 · 성능보다 먼저 확인할 정답과 비교 실험

저장소 루트에서 `python3 docs/planning/map-collab/planner-draft/schedule_replay.py`로 [일정 계산 실험](../../../../planning/map-collab/planner-draft/schedule_replay.py)을 실행한다. C1·C2, 예약 충돌, 미정 이동, 자정 종료와 C23의 200·409·422·200 목업을 대조한다. 이어서 시드 1003으로 60일 299방문에 60분짜리 마지막 1곳을 추가한다. 각 날의 시작·끝과 빈 날을 포함해 359자리다.

| 합성 분포 | 가능한 자리 | 매번 순방향으로 방문을 검사한 횟수 | 사전 방문 계산 + 자리 판정 | 가능 여부 불일치 |
|---|---:|---:|---:|---:|
| 59일 × 5곳, 마지막 날 4곳 | 64 / 359 | 1,910 | 598 + 359 | 0 |
| 50일 비움, 9일 × 30곳, 하루 29곳 | 69 / 359 | 5,698 | 598 + 359 | 0 |

비교 기준은 충돌이 발견되면 일찍 끝낸다. 방문 검사와 자리 판정은 비용이 다르다. 위 숫자는 합성 데이터의 연산 횟수이며 지연 시간 개선율은 미측정이다. 실제 방문 300개일 때는 추가를 막고 기존 방문 이동만 허용한다.

**BE 포트폴리오 실험 순서**. 동일한 일정으로 ① 여행 전체 재계산과 영향 날짜만 계산 ② 해당 날짜에서 모든 후보 재계산과 양방향 계산 ③ 단독 편집과 20명 동시 편집을 각각 비교한다. 저장 결과와 첫 오류 대상, 요청별 SQL·잠금 대기·계산 CPU·p95·롤백과 중복 이벤트 수를 남긴다. 5절 B1~B5의 환경과 반복 조건을 따른다. 후보가 하나뿐인 일반 이동에는 별도 사전 계산을 생략한다. 시간 차이가 작으면 단순한 하루 계산을 유지한다.

## 1. 기존 코드에서 확인한 위험과 선행 조건

| 근거 | 관찰 | 적용안과 회귀 검사 |
|---|---|---|
| [방 생성](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/CreateMapRoomUseCase.java) · [JDBC](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/persistence/mapcollab/JdbcRoomRepository.java) | 방·최초 회원·생성 이벤트와 최초 초대가 별도 커넥션에서 커밋된다. 초대 실패 시 방만 남을 수 있다 | 기존 경로를 유지하고 생성 두 단계를 한 DB 트랜잭션으로 묶는다. 두 번째 INSERT 실패 시 방까지 0건인지 검증. 수동 commit 메서드 위에 @Transactional만 더해도 묶인다고 가정하지 않는다 |
| [초대 발급](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/IssueMapRoomInviteUseCase.java) · [가입](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/JoinMapRoomUseCase.java) · [RoomActor](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/runtime/RoomActor.java) | 초대·가입에서 actor 순번을 읽고 DB만 전진시키는 경로가 있다. 인원·초대 수 검사도 잠금 전이다 | 생성 seq 2 → 초대 3 → 핀 4를 검증. 지금은 핀이 3을 재사용할 위험이 있다. 기존 방 명령 전체가 방 행 잠금 후 DB에서 순번을 할당하고 커밋 뒤 actor를 갱신한다. 19명에서 두 명 동시 가입, 초대 4개에서 동시 발급 시 각 1건만 성공 |
| [WS handler](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabWebSocketHandler.java) · [snapshot](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/GetMapRoomSnapshotUseCase.java) | 재생은 일부 방 이벤트만 전달한다. 핀 목록과 순번도 별도 호출로 읽는다. heartbeat의 60초 초과 분기는 로그만 기록한다 | 방 seq가 뛰어도 플랜 누락으로 간주하지 않는다. 한 lock에서 핀과 lastSeq를 복사한다. ping 송신·실제 close·세션 정리를 통합 테스트한다 |
| [DTO](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/dto/MapCollabDtos.java) · [초대 철회](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/application/RevokeMapRoomInviteUseCase.java) | 발급 응답은 token, shareUrl, expiresAt이고 철회 경로에는 inviteId가 필요하다 | FE가 ID를 추측할 수 없다. 철회 UI 출시 전 생성·발급 응답에 inviteId를 추가하고 재진입용 목록을 설계한다. 철회는 이미 가입한 멤버를 내보내지 않는다 |
| [만료 정리](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/scheduling/mapcollab/MapRoomExpirySweeper.java) · [ADR-0020](../../../../decisions/0020-map-collab-room-state-in-memory.md) | 기본 30초 간격, 최대 50방씩 종료한다. ADR 상태는 proposed다 | 만료 검사는 스위퍼와 독립한다. 만료 처리도 방 잠금 후 마지막 순번을 다시 읽는다. 상태 변경 성공 시에만 종료 이벤트를 쓰고 커밋 후 연결을 닫는다 |

위 표는 코드 검토로 찾은 위험이다. 실제 서버 장애를 재현한 결과와 구분한다. 기존 방 쓰기 보강은 신규 초안 기능 공개 전에 해결한다.

### 1.1 편집 기한과 초대 기한을 분리한다

**공동 플랜은 여행 전·중·후 모두 편집할 수 있다.** 일정을 한 달 전에 만들거나 여름 여행을 겨울로 미뤄도 원본·참여자·방문 ID가 유지된다. 출발일을 넘기거나 마지막 접속에서 72시간이 지나도 읽기 전용으로 바꾸지 않는다. 소유자가 삭제하거나 접근권이 사라진 경우에는 편집할 수 없다.

| 대상 | 제안 | 만료·종료 시 처리 |
|---|---|---|
| 지도 전용 임시방 MAP | 기존 생성 후 72시간 유지 | 기존 종료 처리. 임시방을 만들고 플랜 생성을 끝내지 않은 경우 포함 |
| 공동 원본 PLANNER | `expires_at = NULL`. 단순 미접속, 여행 종료, 개인 사본 저장으로 닫히지 않는다 | 현재 회원은 `GET /me/trip-plans`에서 계속 편집한다. 회원 권한은 매 요청 재검사한다 |
| 초대 링크 | 발급 후 72시간까지 신규 가입 가능. MAP만 방 만료 시각과 비교해 더 짧은 쪽 적용 | `now >= expiresAt`이면 신규 가입 거절. 발급·철회·재발급이 기존 참여자의 멤버십에 영향을 주지 않는다 |
| 소켓·커서·편집 임대 | 접속 중에만 유지. 30초 임대는 활성 탭에서 갱신 | 세션 종료 후 재인증·재접속한다. 원본 유지 비용과 연결 유지 비용을 분리한다 |
| 개인 보관본 | 선택한 revision의 개인 사본 | 원본 수정·공유 종료로 덮어쓰지 않는다. 새 버전 저장은 명시적 동작이다 |

**생성과 재진입**

1. 플래너에서 새 여행을 만들면 전용으로 새 임시방을 만들고 곧바로 createPlan을 호출한다. 임시방 생성 응답의 초대 링크는 노출하지 않는다. 기존 지도방에서 장소를 가져올 때는 선택한 장소만 새 플랜으로 가져온다.
2. 방을 잠근 뒤 기존 createPlan 영수증이 있으면 권한과 지문을 확인하여 먼저 재생한다. 최초 전환은 유효한 MAP, OWNER 본인만 가입, 활성 핀·다른 접속 없음이 조건이다. 충족하지 않으면 `409 ROOM_NOT_PRIVATE`로 기존 방을 유지한다. 이미 만료됐다면 `410 ROOM_EXPIRED`다.
3. 같은 트랜잭션에서 임시 링크를 전부 철회하고 방을 PLANNER로 전환한다. expires_at을 null로 바꾸고 플랜·날짜·생성 이벤트를 기록한다. 한 단계라도 실패하면 롤백한다. 철회 이벤트는 기존 방 순번을 사용한다. 커밋 후 기존 actor를 폐기해 예전 만료 시각이 남지 않게 한다. 새 초대는 사용자가 요청할 때만 발급한다.
4. `listMyPlans`는 활성 PLANNER와 현재 멤버십을 JOIN하고 제목, 기간, 역할, 최신 revision, updatedAt을 반환한다. 원본 수정 시 updated_at도 갱신한다. 커서·조회·접속은 순서를 바꾸지 않는다. 목록은 개인 사본 조회와 독립적이다. 재입장에는 초대 토큰이 필요 없다.
5. 초대 당시 고지 문구는 ‘링크는 72시간 동안 유효해요. 참여한 사람은 공유가 끝날 때까지 함께 편집할 수 있어요.’로 한다. 장기 공유 공개 전에 OWNER의 참여자 제거와 MEMBER의 나가기, 원본 삭제 시 확인 절차를 반드시 별도 계약으로 확정한다. 권한 회수 시 방 잠금 → 멤버십 제거 → 해당 임대·연결·캐시 정리 순으로 처리하고 이전 링크 재사용을 막기 위해 남은 링크를 철회한다. 기존 개인 사본은 원격 회수되지 않음을 고지한다.

**배포와 운영 조건**

- [현재 Room](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/domain/Room.java)은 expiresAt을 필수로 받고 [기존 WS](../../../../contracts/schemas/map-collab-ws-message.schema.json) WELCOME도 문자열만 허용한다. SQL만 바꾸면 안 된다. 신규 플래너용 방 상세·가입 요청은 `X-Onmaru-Planner: 1`, WS는 `?planner=1`로 구분하고 해당 WELCOME.room.expiresAt과 REST 방 expiresAt만 nullable로 확장한다. CORS 허용 헤더·FE 타입·JDBC null 매핑·만료 비교와 임대 종료 계산을 함께 변경한다. 초대 expiresAt은 항상 필수다. 기존 MAP 전용 목록에는 PLANNER를 섞지 않는다. 구버전 클라이언트의 PLANNER 접근은 가입 전 차단하고 업데이트 안내를 제공한다.
- [기존 스위퍼](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/scheduling/mapcollab/MapRoomExpirySweeper.java)가 먼저 후보를 읽었더라도, 반드시 잠금 획득 후 `room_kind='MAP' AND status='ACTIVE' AND expires_at <= clock_timestamp()`를 다시 검사한다. 조건부 갱신 0건이면 종료 이벤트·세션 종료·캐시 제거도 0건이다. 먼저 만료된 방은 전환하지 않는다.
- 기존 방은 기본 MAP으로 남긴다. 플래너는 DB만 장기 유지한다. 다중 접속이 없어지면 진행 요청과 재진입 경합을 보호한 후 유휴 actor를 제거한다. 무기한 프로세스 상주와 주기적 연장 작업은 필요 없다. 장기 이벤트 이력·영수증 저장량을 관측하고 별도 보존 정책 합의 전에는 임의로 삭제하지 않는다.
- 신규 쓰기 플래그는 모든 서버와 해당 FE가 nullable 시각을 읽을 수 있게 된 뒤 켠다. 롤백 시 새 플랜 생성을 끄고 호환 읽기는 유지한다. 기존 정본과 런타임은 아직 D6을 적용한다. 회원 제거·나가기·삭제 API와 구버전 격리 검증은 이번 설계안의 미구현 출시 조건이다.

### 1.2 방 진입과 유지

```text
로그인 → 내 플랜 원본 목록 또는 초대 가입 → 방 상세와 초안 ID 확인
       → 기존 WS 연결 + PLAN_READY 대기 → 주간 상세와 임대 목록 조회
       → 버퍼에 남은 상위 revision 반영 → 공동 편집
       → 전체 검토 → 개인 보관 → 방이 닫혀도 내 플랜에서 읽기
```

- [기존 controller](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/MapRoomController.java) 기준 기본 경로는 `/api/v1/map-rooms`다. GET `/mine`은 활성 방 목록, POST 루트는 본문 없이 201과 room·invite를 반환한다. 신규 플랜은 이 방 아래에 만든다. 두 REST 호출을 하나의 원자적 호출처럼 보이지 않게 한다. 초안 생성 실패 시 같은 방에서 재개한다.
- 기존 방 POST에는 opId가 없다. 응답 유실 시 자동 재호출을 금지하고 `/mine`에서 사용자가 기존 방을 고르도록 한다. 원문 초대 토큰은 재조회할 수 없으므로 필요할 때 새 링크를 발급한다. 방 생성 자체의 자동 재시도 보장은 후속 계약 과제다.
- POST `/joins`에 `{ "token": "…" }`을 전송한다. 이미 가입한 회원은 alreadyMember로 복귀한다. GET `/{roomId}`은 멤버와 online, GET `/{roomId}/snapshot`은 lastSeq와 pins다. POST `/{roomId}/invites`는 참여 회원, DELETE `/{roomId}/invites/{inviteId}`는 발급자 또는 OWNER다. 방 ID만으로 가입하지 않는다.
- [상한](../../../../../modules/map-collab/src/main/java/com/yrootlab/onmaru/mapcollab/domain/MapCollabLimits.java)은 방당 회원 20, 활성 초대 5, 핀 100, **방과 회원 조합당** WS 3개다. 정원은 오프라인 회원도 센다. 임시방 링크는 방 종료를 넘기지 않는다. 후보 핀 POST `/{roomId}/pins`는 opId·placeId, DELETE `/{roomId}/pins/{pinId}?opId=…`. 플랜 방문 추가는 핀 추가와 별개이고 두 요청을 동시에 보내지 않는다.
- OWNER만 최초 생성·제목·기간·색상 설정을 담당하는 안이다. MEMBER와 OWNER 모두 방문 편집, 팀 메모, 검토, 자기 계정 보관이 가능하다. 초대받은 사람에게 초안이 없으면 ‘방장이 일정을 준비 중이에요’를 표시한다. 멤버 강퇴·소유권 이전·방 연장·수동 종료 API를 기존 기능으로 전제하지 않는다.
- CLOSED면 접근을 거절한다. 시간 만료는 MAP에만 적용한다. 공동 플랜 화면에는 만료 카운트다운을 두지 않는다.
- 연결 0개여도 방은 유지한다. 단일 Spring 인스턴스에서 시작한다. 메모리에는 연결·커서·포커스·방문 ID·핀 캐시만 두고, 재시작 시 DB에서 재구성한다. PLANNER 공개 전 유휴 actor 회수와 재진입 검증을 마친다. 신규 임대는 재시작 시 죽은 세션을 종료 처리하고 회수한다. 다중 인스턴스 전환 전 방별 단일 소유권·세대 검증·노드 간 알림 전달을 별도 검증한다.

## 2. ERD와 저장 경계

[스키마 가이드](../../../../backend_schema_design_guide.md), [V020](../../../../../apps/spring-api/src/main/resources/db/migration/baseline/V020__346_catalog_public_place_ids.sql), [V058](../../../../../apps/spring-api/src/main/resources/db/migration/baseline/V058__map_collab_schema.sql)을 기준으로 한다. 그림은 주요 연결을 보이고 열의 자료형·NULL·키·CHECK·삭제 규칙은 model.sql에 모두 둔다. 기존 room_id, member_id, 공개 placeId를 재사용한다.

```mermaid
erDiagram
    identity_members ||--o{ map_room_members : joins
    map_rooms ||--o{ map_room_members : admits
    map_rooms ||--o{ map_room_pins : contains
    catalog_place_public_ids ||--o{ map_room_pins : identifies
    map_rooms ||--o| trip_plans : hosts
    trip_plans ||--|{ trip_days : spans
    trip_plans ||--o{ trip_custom_places : defines
    trip_days ||--o{ trip_stops : orders
    catalog_place_public_ids o|--o{ trip_stops : catalog
    trip_custom_places o|--o{ trip_stops : custom
    trip_stops ||--o| trip_memos : carries
    map_rooms ||--o{ map_room_sessions : connects
    identity_members ||--o{ map_room_sessions : opens
    map_room_sessions ||--o{ trip_leases : holds
    identity_members ||--o{ trip_leases : edits
    identity_members o|--o{ trip_events : submits
    trip_stops ||--o| trip_leases : protects
    trip_stops ||--o| trip_legs : departs
    trip_stops ||--o| trip_legs : arrives
    trip_plans ||--o{ trip_events : publishes
    identity_members ||--o{ trip_exports : owns
    trip_exports ||--|{ trip_export_versions : preserves
    trip_export_versions ||--o{ trip_export_receipts : confirms
    trip_export_versions ||--o{ diary_jobs : inspires
    identity_members ||--o{ diary_months : budgets
    diary_months ||--o{ diary_jobs : reserves
    map_rooms {
        uuid id PK
        text room_kind
        timestamptz expires_at
    }
    trip_plans {
        uuid id PK
        uuid room_id FK,UK
        text room_kind FK
        text title
        date start_date
        date end_date
        text time_zone
        text[] palette
        int8 revision
        int8 meta_version
        timestamptz created_at
        timestamptz updated_at
    }
    trip_days {
        uuid id PK
        uuid plan_id FK
        date service_date
        int8 day_version
    }
    trip_custom_places {
        uuid id PK
        uuid plan_id FK
        varchar name
        text kind
        numeric lat
        numeric lng
    }
    trip_stops {
        uuid id PK
        uuid plan_id FK
        uuid day_id FK
        int4 position
        varchar place_public_id FK
        uuid custom_place_id FK
        uuid catalog_revision_id
        text catalog_provider
        text catalog_category
        date catalog_data_as_of
        text catalog_name
        numeric catalog_lat
        numeric catalog_lng
        int4 stay_min
        int4 fixed_start_min
        int8 cost_krw
        int8 stop_version
    }
    trip_legs {
        uuid day_id FK
        uuid from_stop_id FK,PK
        uuid to_stop_id FK,UK
        text mode
        int4 travel_min
    }
    trip_memos {
        uuid stop_id FK,PK
        varchar body
        int8 memo_version
    }
    trip_leases {
        uuid stop_id FK,PK
        uuid holder_id FK
        uuid session_id FK
        uuid lease_id UK
        timestamptz expires_at
    }
    trip_events {
        uuid plan_id FK,PK
        int8 revision PK
        uuid op_id
        uuid actor_id FK
        text kind
        bytea request_fingerprint
        jsonb receipt
        uuid[] changed_day_ids
        bool meta_changed
        timestamptz created_at
        timestamptz published_at
        int4 attempts
        timestamptz next_attempt_at
    }
    trip_exports {
        uuid id FK,PK
        uuid owner_id FK
        uuid source_plan_id
        int8 current_version FK
        timestamptz updated_at
    }
    trip_export_versions {
        uuid export_id FK,PK
        int8 version PK
        int8 source_revision
        int4 schema_version
        jsonb snapshot
        timestamptz created_at
    }
    trip_export_receipts {
        uuid owner_id FK,PK
        uuid op_id PK
        bytea request_fingerprint
        uuid export_id FK
        int8 version FK
    }
    diary_months {
        uuid owner_id FK,PK
        date month_kst PK
        int4 reserved
        int4 used
    }
    diary_jobs {
        uuid id PK
        uuid owner_id FK
        date month_kst FK
        uuid op_id
        bytea request_fingerprint
        uuid export_id FK
        int8 version FK
        text state
        int4 generation
        timestamptz expires_at
        jsonb result
        timestamptz created_at
    }
```

### 저장할 값과 계산할 값

| 모델 | DB 제약 | 같은 트랜잭션에서 서비스가 검증할 사항 |
|---|---|---|
| trip_plans, trip_days | 방당 하나, 날짜당 하나. 시작과 끝 포함 1~60일, 서울 시간, 7색 | 빈 날짜도 누락 없이 만든다. 기존 날짜의 dayId는 유지하고 신규 일자의 version은 1이다. 순번과 색상 인덱스는 날짜 차로 계산한다. 활동 중 일정은 플랜당 300방문 상한 제안 |
| trip_custom_places, trip_stops | 카탈로그 ID와 직접 장소 중 정확히 하나. 계획과 날짜·장소의 복합 FK. 날짜별 position 지연 유일 제약 | 카탈로그 이름·좌표는 서버가 가져와 보존. 직접 장소는 이름, 유형, 선택 좌표만 수신. 한쪽 좌표만 오면 거절. 직접 장소 변경은 새 사본으로 연결하고 참조가 없어진 것은 정리한다. 재방문은 별도 stopId |
| trip_legs | 두 끝 모두 같은 날짜 FK, 각 방문당 진입과 진출 각각 최대 1개, 자기 연결 금지 | 일자별 position이 1..N인지 확인하고 정렬된 인접 쌍의 집합과 실제 구간 집합을 비교한다. N−1개만 검사하면 고리와 누락을 놓친다. 다른 날로 이동 전 원본 구간을 먼저 제거한다 |
| trip_memos, trip_leases | 각 stop_id 한 행. 삭제 시 FK cascade, 임대는 기존 map_room_sessions 참조 | 최초 메모 없음은 version 0, 첫 기록 1, 지우기는 null과 증가한 버전 유지. 세션의 방·회원·유효 연결을 대조한다. 임대 소유자의 이름은 room 상세와 조합한다 |
| trip_events | PK(plan_id,revision), UNIQUE(plan_id,op_id), 미발행 부분 인덱스 | 1번 생성부터 변경당 1행. 영수증과 발행 대기, 변경 기록이 같은 변경을 공유한다. 성공 응답 data만 보관하며 본문·대화·위치·임대 증명은 넣지 않는다 |
| trip_exports, trip_export_versions, trip_export_receipts | 회원·원본당 1개, 버전별 불변 스냅샷, 동일 원본 revision 중복 방지, 현재 포인터는 지연 FK | source_plan_id는 방 삭제와 독립된 출처 값이다. 검토 결과 전체를 서버에서 복사한다. version은 1부터 증가. 동일한 여행을 각자 따로 보관한다. 버전 본문은 INSERT만 허용하고 변경은 새 버전 발행으로 제한한다 |
| diary_months, diary_jobs | 소유자·한국 월별 used + reserved ≤ 3, 회원별 opId 유일, 작업과 해당 소유자의 보관 버전 연결 | 후속 기능이다. 기존 [월 크레딧 논의](../../../../decisions/adr-897-monthly-credit-ledger.md)와 중복 차감 여부 확정 후 활성화한다 |

**삭제와 보존** — 닫힌 방은 즉시 접근 차단한다. CLOSED 전환과 물리 삭제는 다르다. 공동 원본은 시간 경과로 제거하지 않는다. 명시적 삭제 시점과 복구 기간은 정책 승인 전까지 미정이다. 보관본은 계정 소유자의 별도 데이터다. 계정 삭제 시 진행 중 작업 취소, 결과 파일 삭제, 사본 정리와 기존 방 멤버·핀 FK 처리를 함께 검증한다. 팀 메모가 개인 사본에 포함된다는 사실을 사전 고지한다. 보관 기간·회원 탈퇴 처리와 파일 삭제 정책 승인 전 운영 배포하지 않는다.

**조회** — summary는 전체 기간, days는 날짜 오름차순 최대 7일, stops는 position 순, legs는 출발 순이다. 플랜·일자와 전체 요약, 대상 방문·장소·메모, 대상 구간을 일괄 조회한다. 300방문 한도에서 먼저 측정한다. 검토·보관본은 같은 Review 구조를 사용하고 화면용 별도 그래프 테이블을 두지 않는다.

## 3. FE 호출 규약

세션 쿠키 `__Host-onmaru-session`을 포함한다. 변경 시 기존 GET `/auth/csrf`의 token을 X-CSRF-TOKEN에 보내고 CSRF 쿠키와 허용 Origin 검사를 통과해야 한다. 모든 비공개 응답은 no-store다. 아래 신규 경로는 `/api/v1` 기준이며 성공은 `{schemaVersion:"1.2",data:…}`, 실패는 `{schemaVersion,code,message,requestId,details}`다. 기존 방 응답에는 data 래퍼를 추가하지 않는다. ID는 UUID, 버전은 JS 안전 정수, 날짜는 YYYY-MM-DD, 감사 시각은 UTC ISO 8601, 시각은 서울 자정부터의 정수 분이다.

| 화면과 operationId | 경로 | 동작 |
|---|---|---|
| S01 createPlan / findRoomPlan | POST / GET `/map-rooms/{roomId}/trip-plans` | 생성 시 opId와 제목·기간·시간대. 201 PlanRef, 같은 키는 최초 영수증 재생. 다른 키로 중복 생성 시 409 PLAN_EXISTS 후 GET. 조회 결과 없으면 404 PLAN_NOT_FOUND |
| S01S/A readPlan | GET `/trip-plans/{planId}` | limit 기본 7. 처음에는 anchorDayId가 포함된 여행 주부터 읽는다. cursor와 anchor는 배타적. cursor에 planId·revision·다음 날짜를 고정하고 타 계획 혼용 거절. 변경 시 409 PAGE_STALE 후 보던 날짜 기준으로 다시 요청 |
| S02~10, S17~18, S26~30, S36~39, S44~50 editPlan | POST `/trip-plans/{planId}/commands` | 1~30건 순차 검증, 전체 성공 200 Receipt 또는 전체 롤백. opId 하나, 변경당 revision 한 번. 응답은 변경 날짜와 clientId→stopId 대응이다. 최신 행은 readPlan으로 가져온다 |
| S26·S36·S49 previewPlan | POST `/trip-plans/{planId}/preview` | 방문·구간 명령을 적용한 예상 시각과 합계. 저장 없음. 8.4절 참고 |
| S35 listChanges | GET `/trip-plans/{planId}/changes?after=41&limit=50` | after 초과, revision 오름차순, limit 기본 50·최대 100. throughRevision은 마지막 반환값 또는 after. hasMore면 이어 읽는다. 미래 값·이력 공백은 409 RESYNC_REQUIRED. 메모 본문이나 복원용 diff는 제공하지 않는다 |
| S33~34 listLeases | GET `/trip-plans/{planId}/leases` | 활성 임대와 서버 시각. 토큰은 반환하지 않는다 |
| acquireLease / renewLease / releaseLease | POST / PUT / DELETE `/trip-plans/{planId}/stops/{stopId}/lease` | 선점·갱신은 sessionId와 클라이언트가 새 편집마다 생성한 무작위 leaseId를 본문에 넣는다. 해제는 X-Plan-Session, X-Plan-Lease 헤더로 전송, 성공 204 |
| S46 saveMemo | PUT `/trip-plans/{planId}/stops/{stopId}/memo` | 임대 증명, expectedMemoVersion, opId, text. 공백 삭제 의도는 null로 보낸다. 일반 텍스트 240자. 성공 200 Receipt |
| S21~24 reviewPlan | GET `/trip-plans/{planId}/review?revision=42` | 지정 revision과 현재가 같을 때만 전체 일정과 합계를 반환한다. 한 주만 보고 저장해도 여행 전체 대상이다 |
| S25 saveExport | POST `/map-rooms/{roomId}/trip-plan-exports` | 최초 replaceExportId와 expectedExportVersion은 둘 다 null. 교체는 둘 다 필수. 검토한 expectedRevision만 허용. 성공 200 ExportRef |
| S40 listMyPlans | GET `/me/trip-plans` | 참여 중인 원본. 목록 기본 20·최대 50, updatedAt·planId 내림차순 커서, 각 항목의 roomId·planId로 재입장 |
| S40 listExports / getExport | GET `/me/trip-plan-exports` 및 `/{exportId}` | 목록 기본 20·최대 50, updated_at과 id 내림차순 커서. 상세 version 생략 시 최신. 사본 ID와 소유자를 함께 검사 |
| S41~43 requestDiary / getDiary | POST `/me/trip-plan-exports/{exportId}/diaries`, GET `/me/diary-jobs/{jobId}` | 후속. 버전과 opId로 202, 조회는 200. 완료 시 4장. 생성 실패와 재열람은 차감 없음 |

### 편집 명령의 의미

`baseRevision`은 FE가 읽은 버전이다. 미래 값은 거절하고, 과거 값은 관련 버전이 모두 일치할 때만 허용한다. expectedMetaVersion은 모든 명령에서 검사한다. expectedDayVersions에는 원본과 목적지를 포함한 기존 영향 날짜를 한 번씩 넣는다. 메타 명령은 단독으로 보내고, 날짜 축소로 삭제할 날의 버전도 포함한다. 요청 내부의 각 버전 비교 기준은 시작 시점이며 변경은 배열 순서로 계산한다. 같은 방문을 한 배치에서 두 번 수정하지 않는다.

| type | 필드와 검증 |
|---|---|
| addVisit | 새 clientId, place, toDayId, anchor, 양쪽 구간, 체류·시작·비용·메모. place는 placeId 또는 custom 중 하나. 다건 추가는 앞서 만든 clientId를 이후 anchor에서만 참조 가능. 기존 stopId와 clientId 충돌 금지 |
| moveVisit | stopId와 expectedStopVersion, fromDayId·toDayId, 원래 자리 bridgeLeg, 새 자리 양쪽 구간과 fixedStartMin. 같은 날은 자기 자신을 제거한 뒤 이웃을 해석한다. 다른 날 이동도 ID·메모·지출 유지 |
| removeVisit | 원본 일자, 방문과 버전, 남은 앞뒤를 연결할 bridgeLeg. 마지막 방문을 빼면 일자만 남는다. 확정 삭제 후 같은 ID 부활 금지 |
| updateVisit | 체류·고정 시작·비용 전부 제출. custom 생략은 유지, 직접 입력 방문에서만 수정 가능. 재방문에 영향을 주지 않는다 |
| updateLeg | 해당 날짜에서 실제로 인접한 fromStopId·toStopId와 수단·분. 역방향·다른 날 불가 |
| rename / setPalette | 제목은 NFC·앞뒤 공백 제거 후 1~30 사용자 인식 문자. 7개 색상 슬롯은 여행 첫날부터 순환한다 |
| shiftRange | 여행 시작일만 변경하고 방문 순서와 일자 ID를 보존한다. 8.3절 참고 |
| resizeRange | 전체 baseRevision 일치 필수. 기간 밖의 비어 있지 않은 날짜 ID 집합과 confirmedRemovedDayIds가 정확히 일치할 때만 삭제한다. 보존할 방문은 먼저 이동하고 최신 버전으로 재시도한다 |

**이웃과 시간** — anchor의 afterStopId는 직전, beforeStopId는 직후다. 두 값 모두 null은 비어 있는 날이다. 없는 이웃의 구간은 null, 존재하는 이웃의 구간은 mode를 포함한 객체다. 원래 앞뒤가 모두 남을 때만 bridgeLeg를 보낸다. travelMin이 null이면 미확인이고 0은 확인한 0분이다. 좌표가 없을 때도 수동 시간은 허용한다. 첫 방문은 고정 시각 또는 10:00 기본값으로 계산한다. 기존 첫 시각 유지가 필요하면 FE가 새 첫 방문의 fixedStartMin에 명시한다.

같은 날은 기존 시작 슬롯을 우선 유지한다. 시간 고정 방문을 자동으로 덮지 않는다. 이동 전후 첫 방문이 바뀌는 경우 원래 첫 방문에 사용자가 지정한 고정 시각이 있다면 해제 동의를 받아 별도 수정 후 재정렬한다. 다른 날에 자동 배치하는 경우 직전 종료 + 확인된 이동으로 계산한다. 일정 뒤쪽의 다음 고정 시각까지 남는 시간은 대기다. 도착이 고정 시각보다 늦거나 종료가 1440을 넘으면 422로 변경을 보류한다. 이동 미정 뒤에는 다음 고정 시작까지 계산 시각과 총 대기를 null로 둔다. 위치 미정과 미확인은 저장 가능하되 검토에서 누락을 표시한다. 비용 null은 통계 분모에서 빼고 0원은 입력으로 센다.

### C1~C3를 FE에서 재현하기

[examples.json](../../../../planning/map-collab/planner-draft/examples.json)에서 C1은 revision 41, 첫날 v7, 둘째 날 v3, 한옥마을 v2를 전제로 한다. 둘째 날 남부시장 뒤에 도보 10분을 붙인다. 응답은 42와 두 날짜 ID다. 재조회 후 첫날 v8·100분, 둘째 날 v4·170분, 한옥마을 v3·650~710분(10:50~11:50)이 맞아야 한다.

C2는 같은 시작 상태에서 서연이 남부시장을 20분 늘려 먼저 42를 확정한다. 지민의 이동은 409 DAY_VERSION_CONFLICT다. 현재 날짜를 다시 읽어 11:10 도착·12:10 종료를 보여 주고 사용자가 승인하면 새 opId로 43을 확정한다. C3은 C1 응답만 유실된 상황으로 동일 본문을 보내 기존 42 영수증을 받는다. 예시의 C1과 C2는 독립된 세계다. OpenAPI의 개별 예시는 하나의 순차 세션으로 합치지 않는다.

## 4. 멱등성·정합성·연결 복구

### 4.1 쓰기 단위와 잠금

기본 선택은 단일 Spring 인스턴스와 PostgreSQL READ COMMITTED다. 플랜당 최대 20명, 300방문 제안 범위에서 방 행 하나를 짧게 잠그는 비용을 먼저 측정한다. 독립 날짜도 같은 방에서 커밋은 직렬화하되 오래된 요청을 거절할 때는 관련된 버전만 비교한다. 편집 중 사용자 입력을 기다리는 동안 DB 잠금을 잡지 않는다.

1. 세션·Origin·CSRF와 정적 입력을 검증한다. HTTP와 DB 사이에 하나의 Spring 관리 트랜잭션을 사용하고 JdbcTemplate 등 같은 연결에 참여하는 저장소를 쓴다. 외부 호출과 소켓 송신은 잠금 밖에서 한다.
2. planId로 방을 찾고 `map_rooms FOR UPDATE` → 멤버십 → trip_plans → 영향 dayId 오름차순 → stopId 오름차순 → 임대 → 보관본 순으로 잠근다. 방과 플랜의 대응, 활성 회원, 역할, 종료·만료를 재검증한다. 가입·철회·만료 처리도 방 잠금 선행. 기존 actor 모니터와 DB 잠금의 역순 획득을 금지한다.
3. **버전과 임대 검사 전에 영수증을 찾는다.** 생성은 잠근 방의 유일 플랜에서 확인한다. 동일 (planId,opId), actor, 요청 지문이면 이미 확정된 data를 그대로 돌려준다. 다른 본문·사용자는 409 OP_CONFLICT다. 지문에는 명령 종류·경로 ID·정규화한 업무 필드·버전을 포함하고 배열 순서는 유지한다. CSRF·세션·임대 증명은 제외한다. opId는 사용자 동작 한 건마다 새 UUID를 만들고 전송 재시도에서만 재사용한다.
4. 버전, 이웃, 중복, 임대를 확인한다. 영향 구간을 제거하고 순서를 바꾼 뒤 새 구간을 만든다. 목록과 시간표를 다시 계산하고 제약을 확인한다. 삭제·이동으로 다른 사람이 임대한 방문 시각이 변하면 전부 거절한다. 서버는 요청에 빠진 영향 날짜를 검출한다.
5. 목록·시간·비용·날짜가 바뀌는 일자마다 dayVersion을 한 번 올린다. 위치·내용·소속이 바뀐 방문은 stopVersion, 제목·기간·색 변경은 metaVersion, 메모 단독 변경은 memoVersion과 planRevision만 올린다. 생성 시 버전은 1, 비어 있는 메모는 0이다. 모든 성공 편집은 planRevision을 정확히 1 올리고 그 번호로 trip_events와 receipt를 한 번에 기록한다. 실질 변경이 없는 신규 요청은 422 NO_CHANGE다. 생성 이벤트는 revision 1이다.
6. 커밋 오류는 영수증까지 롤백한다. 교착이나 일시 잠금 실패는 서버에서 같은 opId로 최대 1회 재시도하고 계속 실패하면 503이다. FE는 타임아웃·5xx 때 먼저 같은 본문을 재전송한다. 뒤늦은 성공으로 현재 화면 버전을 낮추지 않는다.

**보관 예외** — 인증된 ownerId와 opId로 보관 영수증을 먼저 검사한다. 원본 접근 종료 후에도 본인의 이전 성공만 재생한다. 요청 지문에 roomId와 planId도 포함한다. 신규 저장은 방 잠금 후 재검사하고 검토한 planRevision과 교체 대상 버전을 확인한다. 핀·초대만 바뀌어도 재확인이 뜨던 expectedSeq 조건을 제거한다. 동일 원본 revision을 이미 보관했다면 최초 저장 재시도는 기존 버전을 반환하고 영수증만 추가한다. 과거 사본을 지정한 교체 요청은 409 EXPORT_VERSION_CONFLICT다. 최초 사본은 버전 1, 교체는 1 증가. 동시 최초 INSERT 경합은 유일 위반 후 롤백하고 소유자와 지문을 다시 확인한다. 전체 스냅샷·현재 포인터·영수증은 단일 커밋이다.

**조회 일관성** — 페이지·검토는 읽기 전용 REPEATABLE READ에서 처음 읽은 revision과 목록·집계를 함께 반환한다. 요청 사이에 DB 트랜잭션을 유지하지 않는다. 저장 시 서버가 승인된 버전으로 다시 조립한다. 초안 영수증은 초안 수명, 보관 영수증은 보관본 수명 동안 유지한다. 종료 후 초안 명령은 재생하지 않는다. 방·초대 발급 POST에는 이 규칙을 소급 적용하지 않는다.

### 4.2 편집 임대

- 드래그는 임대를 미리 잡지 않는다. 날짜 이동·삭제는 버전과 기존 임대 유무를 확인한다. 방문 상세 저장(updateVisit)과 메모는 본인의 유효 임대가 필수다. 다른 작업으로 내가 잠근 방문이 바뀌는 경우에도 leaseProofs에 증명을 넣는다. 제3자가 소유한 임대는 거절한다.
- sessionId는 PLAN_READY로 본인에게만 보낸 map_room_sessions.id다. 현재 로그인과 연결된 소켓, 방, 회원, disconnected_at, 만료를 매번 대조한다. leaseId는 소유자 탭 메모리에만 두는 새 UUID다. 단독으로 편집 권한을 부여하지 않는다. 플래너 임대는 서버 시각 + 30초로 설정한다.
- 같은 유효 임대의 POST 재시도는 기존 만료 시각을 반환한다. PUT은 10초마다 같은 쌍으로 현재 시각부터 연장한다. 만료 후 PUT으로 되살릴 수 없다. 명시적으로 새로 선점할 때 leaseId를 교체한다. DELETE는 쌍이 맞을 때만 제거하고 이미 없으면 204다. 다른 임대라면 409다. 편집 종료 시 FE가 해제하고 끊김 시 서버가 회수한다. 유실되면 TTL로 해제한다.
- 권한 상실은 즉시 구독 차단, 만료는 쓰기 차단이다. 연결이 끊기면 초안을 보존하고 재접속·재선점·최신 버전 비교를 거친다. 변경된 본문을 자동 덮어쓰지 않는다. 임대의 선점·반환은 일정 revision을 올리지 않는다.

### 4.3 WebSocket 사용 결정

**일정 편집은 REST 한 경로, 알림은 기존 방 WS 한 연결**로 정한다. 양방향 커서와 멤버 상태가 이미 있어 SSE를 추가할 필요가 없다. 기존 PIN_ADD·PIN_REMOVE는 유지하되 일정 변경을 핀 이벤트로 변환하지 않는다. 플래너에 두 번째 WS나 주기적인 지도 REST 폴링을 추가하지 않는다.

1. 기존 `/api/v1/map-rooms/{roomId}/ws`에 `?planner=1` opt-in을 제안한다. 서버의 Origin·로그인·멤버십 검사를 유지한다. 플래너 연결은 최초 및 재접속 때 lastSeq를 생략해 플래너용 WELCOME을 받고 추가로 PLAN_READY를 받는다. 기존 클라이언트는 확장 메시지를 받지 않는다. 기존 서버가 옵션을 무시하고 5초 안에 READY가 없으면 공유 편집을 읽기 전용으로 전환하고 재연결을 제공한다.
2. 이벤트 수신기를 먼저 등록하고 읽기 중 알림을 버퍼링한다. READY의 planId가 null이면 revision 0, 최초 생성 후 변경 알림으로 조회한다. WELCOME.lastSeq는 방 기준이고 planRevision은 일정 기준이다. 서로 대소 비교하지 않는다.
3. PLAN_CHANGED는 커밋된 변경의 무효화 신호다. 자기 opId면 낙관적 UI를 확정 대기로 표시하되 생성 ID 대응은 HTTP 영수증에서 받는다. 이벤트 수신만으로 적용 완료 revision을 올리지 않는다. 예를 들어 41을 보고 43을 받으면 changes?after=41을 읽어 42~43의 날짜를 모두 무효화한다. 현재 화면을 다시 읽고 미조회 주는 재방문 때 갱신한다. 연속 이력을 못 받으면 전체 요약과 현재 주를 새로 읽는다.
4. PLAN_HEAD는 25초마다 현재 revision과 서버 시각을 전달해 마지막 알림 유실을 찾는다. PLAN_LEASES_CHANGED는 목록 재조회 신호다. 임대는 만료 시각과 탭 복귀 때도 재검사한다. Ping/Pong 25초·60초 타임아웃과 로그인 만료 재검사를 구현 조건으로 둔다. HEAD와 ping은 다른 메시지다.
5. `4010 ROOM_CLOSED`는 재접속 종료, `4000 SUPERSEDED`는 이전 탭 자동 재연결 금지, `4029 SLOW_CONSUMER`와 네트워크 단절은 지터를 섞어 1·2·4·8·16·최대 30초 간격으로 재접속한다. 로그인 만료는 재인증한다. 같은 방의 네 번째 탭이 첫 탭과 서로 끊는 루프를 막는다.
6. 단일 인스턴스에서 미발행 이벤트를 planId별 revision 오름차순으로 한 발행자가 읽는다. DB 커밋 후 소켓 큐에 넘기고 published_at을 기록한다. 실패 시 attempts와 next_attempt_at을 갱신하고 앞선 실패를 건너뛰지 않는다. 별도 워커 확장 전까지 중복 발행을 허용하고 FE가 제거한다. published_at은 수신 확인이 아니다. 접속자 0명일 때도 이력은 남기고 전달 처리를 종료한다. 느린 연결은 커서를 먼저 합치고 필요 시 종료한다. [현재 레지스트리](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabSessionRegistry.java)의 80ms 커서 병합을 재사용한다.

### 4.4 오류별 FE 행동

| HTTP / code | 화면·재시도 |
|---|---|
| 400 VALIDATION_ERROR, 422 INVALID_SCHEDULE / INVALID_ANCHOR / PLAN_LIMIT / NO_CHANGE | details.field, dayIds, stopId로 입력 위치 표시. 수정 전 반복 금지 |
| 401 UNAUTHORIZED, 403 CSRF_INVALID / FORBIDDEN | 재로그인 또는 CSRF 갱신. 권한 회수 시 캐시와 구독 정리 |
| 404 PLAN_NOT_FOUND / STOP_NOT_FOUND / EXPORT_NOT_FOUND | 원본 삭제·접근 불가. 타인 사본 존재를 노출하지 않는다. 방문이 사라지면 날짜로 초점 복귀 |
| 409 DAY_VERSION_CONFLICT / STOP_VERSION_CONFLICT / META_VERSION_CONFLICT / MEMO_VERSION_CONFLICT | 최신 버전과 사용자 입력을 함께 보여 주고 재승인 후 새 opId |
| 409 LEASE_HELD / LEASE_EXPIRED | 담당자·만료 표시 또는 재선점. 다른 세션 증명 재사용 금지 |
| 409 REVISION_CONFLICT / EXPORT_VERSION_CONFLICT / PAGE_STALE / RESYNC_REQUIRED | 검토·해당 페이지를 새로 읽고 바뀐 날을 강조한다 |
| 409 OP_CONFLICT / PLAN_EXISTS | 키 재사용은 요청 버그로 기록한다. 중복 생성일 때만 기존 방의 플랜을 조회한다 |
| 410 ROOM_CLOSED / ROOM_EXPIRED | 쓰기와 자동 재시도 중단. 개인 보관본이 있으면 열기 |
| 429 RATE_LIMITED / DIARY_QUOTA_EXCEEDED | 대기 가능하면 details.retryAfterSeconds 사용. 월 한도는 다음 KST 월 안내 |
| 500 / 503 | 확정 여부 불명. GET 재조회 또는 멱등 쓰기만 같은 키로 재전송. 초대 발급·방 생성은 자동 반복 금지 |

### 4.5 탐색과 AI 경계

- [FE 추적표](../../../../specs/traceability/fe-be-traceability-matrix.md)의 MAP-F001/004는 [map-info](../../../../contracts/openapi/map-info.openapi.yaml) 목록·상세와 대조한다. `/api/v1/map/info/places`의 bbox와 cursor는 이름 검색 기능이 아니다. 현 단계 한옥 검색은 불러온 한옥 범위임을 표시한다. 일반 식당·숙소는 직접 입력하고 주소 변환 실패를 이유로 이름 저장을 막지 않는다.
- MAP-F002는 [실제 controller](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/insights/InsightsController.java)의 GET `/api/map/heat?lat=&lng=&level=&radius=`를 사용한다. 시군구 관측값과 no-store를 유지한다. 장소 단위 실시간 대기시간을 만들지 않는다. 데이터 부족·조회 실패·표시 끄기를 구분한다.
- [Journey OpenAPI](../../../../contracts/openapi/journey.openapi.yaml)의 탐색 실행과 개인 대화는 기존 계약을 따른다. 선택한 장소만 addVisit으로 변환한다. 탐색 문맥을 요구하는 saved-journeys와 수기 여행 보관은 분리한다. FastAPI나 외부 모델이 DB에 일정을 직접 쓰지 않는다.
- 일기 요청은 소유자와 보관 버전을 먼저 검사하고 KST 월 행을 생성·잠근 뒤 회원별 opId를 재확인한다. 동일 요청은 기존 jobId와 현재 상태, 다른 본문은 409다. 최초 요청만 잔여량을 예약하고 커밋 후 실행한다. worker는 세대·상태 조건으로 단 한 번 성공 전이하며 reserved를 used로 이동한다. 실패·만료는 예약만 반환한다. 월 경계에서도 원 예약 월을 정산한다. 부분 이미지 실패·늦은 성공·재조회는 추가 차감하지 않는다. 대화·팀 메모·위치 원문은 생성 입력에서 제외한다.

## 5. 성능 가설과 포트폴리오 증거

**측정 전 목표**다. 도구 후보는 PostgreSQL Testcontainers, Spring 통합 테스트, k6, Micrometer와 개발 DB의 EXPLAIN (ANALYZE, BUFFERS)다. 운영 사용자 데이터는 쓰지 않는다.

| 실험 | 비교할 구현과 조건 | 판정 기준 |
|---|---|---|
| B1 주간 조회 | 날짜·방문별 추가 조회와 일괄 조회 비교. 메타·일자 → 방문과 장소 → 구간 → 메모 유무·임대를 묶어 조회. 같은 7일에 14·70·300방문 | 인증 쿼리 별도, 본문 SQL ≤ 5회 목표. 행 중복·전송량·p50/p95/p99·실행 계획 비교. 조인 한 번의 행 폭증도 확인 |
| B2 충돌 비용 | 같은 플랜 2·10·20명과 여러 플랜 분산 부하 비교. 루트 잠금 대기와 날짜 재정렬 갱신 행 수 측정 | 정상 이동 p95 ≤ 250ms 제안. 예상 409와 5xx를 분리하고 유실·중복·부분 반영 0건. 대기 병목 확인 후에만 날짜별 잠금과 순번 발급 구간 단축 검토 |
| B3 재접속 | WS 발행 직전·직후 프로세스 중단, 동일 opId 재전송, 역순 수신 | 복구 후 두 화면과 DB의 순서·합계 일치. 정상 연결 전파 p95 ≤ 500ms, 재연결 후 수렴 p95 ≤ 2초 목표. 미발행 최고 대기 시간 기록 |
| B4 저장과 비용 | 동시 보관 20회, 잔여 일기 1회에 서로 다른 20요청, 중복 완료 콜백 | 동일 보관 키에 버전 1개, 일기 성공 최대 1건, 음수·이중 차감·만료 예약 잔류 0건 |
| B5 읽기 캐시 판단 | 우선 일괄 조회와 인덱스로 측정. 반복 검토가 병목일 때만 planId·revision별 집계 캐시 실험 | 권한 재검사 후 집계만 사용. 적중률과 p95, 메모리, 무효화 오류를 함께 비교. no-store 지도 응답과 개인 메모는 제외 |

**재현 절차** — C1과 C2는 각각 초기화한다. C2에서 B가 먼저 커밋하면 sun 버전 4, 11:00 시장 종료다. A의 첫 명령은 충돌하고 재확인하면 11:10~12:10 방문, 둘째 날 총 190분이다. C3은 동일 키 병렬 20회와 다른 본문 재사용, C4는 같은 회원 다른 탭과 임대 만료, C5는 저장 직전 수정과 만료 후 열람, C6은 지도 응답 역순을 확인한다. 추가로 양방향 날짜 이동을 동시에 시작하고, 구간 삭제 직후 강제 실패시켜 원래 일정이 보존되는지 검사한다.

- 같은 DB 크기·CPU·풀 크기·커밋·데이터 시드로 1분 예열, 5분 측정, 3회 반복한다. 읽기 80%, 이동 15%, 메모 5%와 충돌 집중 부하를 분리한다. 처리량·실제 표본 수·오류율을 붙인다. 과부하에서 버려진 요청도 센다.
- 클라이언트 왕복과 서버 처리, DB 잠금 대기, 커밋→발행, 상대 화면 반영을 나눠 기록한다. 테스트 runId와 opId는 비식별 테스트 추적에만 사용하고 운영 지표 라벨은 연산·결과·부하 구간으로 한정한다. 초대 원문·메모·대화·좌표·쿠키·키는 로그에 남기지 않는다.
- 면접 자료는 실패 재현 타임라인, 제약 위반을 막는 테스트, 쿼리 계획 전후, 부하 결과와 기각한 대안 한 가지로 구성한다. 예를 들어 루트 잠금으로 정합성을 얻은 대신 같은 방의 쓰기 지연이 어디까지 늘었는지 밝힌다. 실험 전 개선율을 쓰지 않는다.

## 6. 구현 순서와 승인할 사항

1. **두 사람의 하루** — 동봉한 C1·C2 예제를 FE와 검토하고 오류 봉투와 시간 규칙을 확정한다. Spring에 명령 서비스와 PostgreSQL 제약, FE에 G2 목록과 미리보기를 연결한다. 재방문·위치 미정·긴 여행·동일 시각 충돌을 통과시킨다.
2. **방과 보관** — 임대·WS 복구·변경 기록·보관본을 연결하고 C3~C5를 자동화한다. 모듈 내부부터 시작한다. 오프라인 다중 쓰기 요구가 생기기 전 CRDT나 별도 브로커는 보류한다.
3. **탐색과 기록** — C6, 온이의 개인 추천 가져오기, 내 플랜 일기 순으로 확장한다. 카카오 검색은 통합안 v0.5의 3초·자동 재시도 없음·비저장 규칙을 적용한다. 별도 주소 변환 공급자는 도입 전 서버 키 보관, 전체 5초 예산과 일시적 5xx 1회 재시도, 사용자당 초당 2회, 429 대기, 페이지 상한·중복 제거, 좌표 검증, 오류율·쿼터 관측을 확정한다. 생성 요청은 멱등성이 보장되지 않으면 자동 재호출하지 않는다.
4. **결정 후 정본화** — 방당 초안 수, 한 여행의 방문 상한, 임대 시간, 기간 단축·보관본 삭제, 월 한도와 비용 정책을 승인한다. 실행 Issue별로 FE 추적표·OpenAPI·WS schema·fixtures를 갱신하고, 스키마 변경 PR에 Flyway와 DB 정본을 함께 반영한다. 이번 문서는 설계 제안만 포함한다.

## 7. 검증 기록과 남은 통합 테스트

v0.3에서 PostgreSQL 17 격리 DB에 모델과 check.sql을 다시 적용했다. 임시방의 null 만료, 임시방에 직접 플랜 연결, 플래너에 유한 만료 지정은 거절됐다. 발급 후 72시간 경계의 초대와 90일 뒤 만료 후보 조건을 비교했다. 실제 로그인·퇴장·스위퍼 경합·WS 재접속은 통합 테스트가 필요하다. 아래 경합 실험은 v0.2에서 수행했다.

### 2026-12-23 설계 검증

| 확인한 항목 | 결과와 한계 |
|---|---|
| 격리 PostgreSQL 17.11 | V003의 회원 테이블과 V020 공개 ID, V058 방 DDL을 로드했다. catalog_place_identity는 ID만 있는 대역으로 만들고 마이그레이션 예약 기록은 제외했다. 신규 13개 테이블 92개 열을 조회해 ERD를 생성했다. 전체 Flyway 기동 검증은 남았다 |
| check.sql | 다른 플랜의 직접 장소 참조, 날짜 간 구간, 중복 순번, 불완전 좌표, 61일, 동일 opId, 타인 영수증, 월 한도 초과를 거절했다. 순번 교환, 중복 키 직전 변경 롤백, 방 삭제 뒤 개인 보관본 유지도 확인했다 |
| 동일 키 경합 | pgbench 클라이언트 20개·스레드 4개·각 1회. 20/20 트랜잭션 완료, 실패 0, revision 41→42, 두 dayVersion 7·3→8·4, 이벤트 1행. 아래 최소 SQL은 버전·영수증 경합만 검사한다. 실제 이동, HTTP 재시도 응답, WS 발행이나 성능 목표 달성은 입증하지 않는다 |
| 계약 | OpenAPI 3.1 경로 15개·operation 18개, 내장 요청·응답 예시 25개, C1~C3와 WS 기본 4개·포커스 5쌍을 스키마와 대조했다. Mermaid CLI로 ERD 렌더링 확인 |

재검증은 **운영 데이터가 없는 격리 DB**에서만 한다. 기존 참조 테이블을 준비한 뒤 model.sql과 check.sql을 각각 `psql -v ON_ERROR_STOP=1 -f 파일명`으로 실행한다. check.sql은 자체 롤백한다. 아래 경합 실험은 별도의 빈 DB에 방 하나, 해당 플랜 revision 41, 두 일자 버전 7·3을 준비하고 같은 opId가 없는 상태에서 실행한다. 예시 ID는 examples.json을 따른다. pgbench의 각 클라이언트가 동일 사용자의 동일 요청을 반복하는 조건이다.

```sql
BEGIN;
SELECT id FROM onmaru.map_rooms WHERE id='00000000-0000-4000-8000-000000000002' FOR UPDATE;
WITH advance AS (
 UPDATE onmaru.trip_plans p SET revision=revision+1 WHERE id='00000000-0000-4000-8000-000000000001' AND NOT EXISTS
 (SELECT FROM onmaru.trip_events WHERE plan_id=p.id AND op_id='00000000-0000-4000-8000-000000000009') RETURNING id,revision
), days AS (
 UPDATE onmaru.trip_days SET day_version=day_version+1 WHERE plan_id IN (SELECT id FROM advance) RETURNING id
)
INSERT INTO onmaru.trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
SELECT id,revision,'00000000-0000-4000-8000-000000000009','00000000-0000-4000-8000-000000000005','edit','same',jsonb_build_object('planRevision',revision),ARRAY(SELECT id FROM days),false FROM advance;
COMMIT;
```

### API 구현 후 병합 전 검증표

| 순서 | 재현 조건 | 통과 판정 |
|---|---|---|
| 1 | 방 생성의 첫 저장 직후 오류 주입. 이어 초대·가입·철회·핀 추가·종료 경합 | 불완전 방 0개, 정원 초과 0개, DB 순번과 actor 일치. 기존 v1 클라이언트가 확장 메시지를 받지 않음 |
| 2 | 플랜 생성 응답 유실 뒤 다른 사용자가 수정하고 최초 요청 재시도 | 최초 영수증 재생, 재조회 시 최신 버전. 다른 사용자·본문으로 같은 opId를 전송하면 409 |
| 3 | 한 방문을 반대 방향으로 옮기거나 삭제와 이동을 경합. 두 번째 날짜 쓰기 직후 예외 주입 | 한쪽만 성공 또는 전부 롤백. 남은 방문·메모·비용·연결의 합이 일치. 다른 날짜만 고친 요청은 재승인 없이 성공 가능 |
| 4 | 두 탭 동시 선점, 만료 후 다른 사람이 선점, 이전 탭이 지연 PUT·DELETE 전송 | 예전 탭이 새 임대를 연장하거나 빼앗지 못한다. 삭제된 방문에 대한 메모 재시도로 방문이 복구되지 않는다 |
| 5 | 커밋 직후 서버 재기동, WS 발행 후 표시 전 중단, 마지막 이벤트만 유실 | HEAD·재접속으로 새 버전 발견. 지연된 HTTP 영수증·중복 WS를 합쳐 결과 한 번 표시 |
| 6 | 검토 중 핀만 변경, 이어 메모 변경. 같은 계정이 다른 탭에서 사본 교체 | 핀 변경만으로 재검토하지 않는다. 메모 변경은 409. 동일 사본 버전 동시 교체는 최대 한 번 성공 |
| 7 | 월말 1회 남은 계정에 20개 작업, 1월 생성 2월 완료. 완료와 만료 경합 | 1월에만 한 건 정산. 2월 잔량 영향 없음. 타인 사본이나 작업 ID로 상세 조회 불가 |

FE와 BE는 이 검증표를 공유한다. 기존 [도메인 기본값](../../../../planning/map-collab/domain-rules-and-backend-plan.md) D1·3·4·9는 후보 핀에 남긴다. D2·7·8은 유지한다. D6은 MAP에 한정하고 PLANNER는 1.1절을 따른다. D5·10은 탈퇴와 방 종료 시 구독·임대·사본 정리까지 점검한다. 신규 기능 ID와 계약의 정본 승격은 구현 Issue에서 처리한다.

## 8. 플래너 v0.3에서 합의할 구현 규칙

**하루는 공동 플랜 안의 편집 단위다.** 14일 여행은 방 1개, 플랜 1개, 일자 14개다. 참여자가 날짜를 바꿔도 방을 나가거나 다시 가입하지 않는다. 지도만 보는 기존 사용자에게 일정 데이터를 보내지 않는다. [FE 동작·테스트](../../../../planning/map-collab/journey-planner-fe.md) 6~9절과 함께 검토한다.

### 8.1 기존 서비스와 신규 계약을 나누는 기준

| 기존 동작 | 유지할 경로 | 변경 범위와 배포 순서 |
|---|---|---|
| 지도 협업 | [방·초대·핀·snapshot](../../../../contracts/openapi/map-collab.openapi.yaml), WELCOME, PRESENCE, CURSOR(S) | 방 직렬화와 접속 판정부터 보강한다. [기존 DTO](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/dto/MapCollabDtos.java)는 invite에 id가 없다. FE의 invite.id와 맞춰 발급 결과에 `id`를 추가하는 별도 호환 변경이 필요하다. 그 전엔 링크 복사만 제공한다 |
| 플랜 편집 | 기존 로그인·멤버십·공개 장소 ID | `trip-plans`를 Spring 내부 모듈로 추가한다. 후보 핀은 1개 장소를 가리키고, 방문은 같은 장소·다른 날·다른 시간에 각각 ID를 가진다. 기존 핀을 자동 이관하거나 양쪽에 동시에 쓰지 않는다 |
| 온이·여정 | [탐색 턴·실행·SSE·saved-journeys](../../../../contracts/openapi/journey.openapi.yaml) | 개인 탐색과 재개 기능은 유지한다. 추천이 완결되면 FE가 선택한 공개 장소만 방문 명령으로 바꾼다. 개인 대화 ID·프롬프트·취향은 방에 전달하지 않는다. 여러 추천은 화면에서 고른 순서로 한 배치에 담는다 |
| 주소·검색·온기 | MAP-F001~004, 4.5절 | 외부 결과는 열람 전용이며 직접 입력은 독립적으로 시작한다. 별도 주소 변환·전국 검색·실제 길찾기는 공급자와 계약 확정 전 제공 범위를 표시한다 |
| 미리보기·보관 | `previewPlan`, `reviewPlan`, `saveExport` | 편집 직전 영향, 여행 전체 검토, 개인 버전 기록을 각각 분리한다. 개인 사본으로 새 공동 방 열기는 별도 동의와 메모 복제 정책이 필요해 보류한다 |

구현 순서는 기존 방 회귀 테스트 → DB·REST·알림을 비공개 플래그로 배포 → 두 FE 버전 혼합 검사 → 신규 방 일부 공개 순이다. 구버전은 기존 WS 규약만 사용한다. 문제 시 신규 생성과 편집 플래그를 내리고 기존 방·저장본 읽기를 유지한다. 초안 테이블을 롤백으로 삭제하지 않는다. 추가 명령과 오류 코드는 승인 후 정식 OpenAPI·WS 스키마, Flyway, [DB 정본](../../../../database/schema.md), [추적표](../../../../specs/traceability/fe-be-traceability-matrix.md)에 함께 승격한다.

### 8.2 커서·보고 있는 날짜·편집권

[웹·모바일 참여자 화면](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1813)의 ‘지금 3명이 보고 있어요’는 접속 회원 수다. 방 가입자 수, 소켓 수와 다르다. 같은 회원이 세 탭을 열면 한 명으로 세고, 첫 연결과 마지막 종료에서만 PRESENCE 상태를 바꾼다. 재접속의 이전 연결 종료가 새 연결을 지우지 않도록 세션별 제거 후 남은 수를 계산한다.

| 신호 | 송신·수신 | 권위와 수명 |
|---|---|---|
| 지도 포인터 | 기존 `CURSOR` → `CURSORS.payload.cursors[]` | 지도 위 지점의 lat·lng 쌍. 기기 위치·화면 픽셀·줌 값은 보내지 않는다. 개별 회원의 변경분만 병합. null 두 개면 즉시 제거 |
| 일정에서 보는 곳 | 신규 `PLAN_FOCUS` → `PLAN_FOCUS_CHANGED` | 서버가 인증된 memberId를 채운다. DAY·MAP은 dayId, VISIT·DRAG는 dayId와 stopId, CLEAR는 둘 다 null. 일자와 방문이 같은 활성 플랜에 속하는지 확인한다 |
| 실제 편집 | 임대 API → `PLAN_LEASES_CHANGED` → 목록 재조회 | 편집 차단의 근거는 유효 임대와 서버 검사다. 포커스와 드래그만으로 잠그지 않는다 |
| 저장된 변경 | `editPlan` 또는 `saveMemo` → `PLAN_CHANGED` | 확정 후 DB 기록. 원격 화면은 관련된 주만 다시 받아 갱신한다 |

**커서 처리 순서**

1. 기존 [handler](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabWebSocketHandler.java)는 숫자가 아닌 값을 null로 바꿀 수 있다. 파싱 전에 숫자 두 개 또는 명시적 null 두 개만 받는다. 위·경도 범위와 유한성도 검사한다. 형식 오류는 기존 ERROR/VALIDATION_ERROR로 처리한다. 위치를 로그로 남기지 않는다.
2. 지도는 FE 10Hz, 방어 상한은 기존 회원당 20Hz다. [registry](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/mapcollab/ws/MapCollabSessionRegistry.java)의 80ms 병합은 유지한다. 현재 순회 후 clear 사이 새 좌표가 지워질 수 있다. 방마다 짧은 잠금 안에서 최신값 맵을 교체한 뒤 이전 맵만 전송한다. 송신은 잠금 밖 단일 세션 큐로 직렬화한다. 4KB를 넘는 묶음은 회원 경계에서 나눠 보낸다. 유실 가능한 커서 때문에 편집 응답이나 변경 알림을 버리지 않는다.
3. `?planner=1` + PLAN_READY 연결만 새 포커스 메시지를 송수신한다. 수신자에게 sessionId·leaseId를 노출하지 않는다. 회원당 포커스 초당 최대 5회 제안. day/stop 소속은 커밋 후 갱신하는 방 내 ID 집합으로 확인하고 캐시가 준비되지 않았으면 신호를 생략한다. 오래된 ID는 버린다. 10Hz 커서마다 DB를 조회하지 않는다.
4. 지도와 포커스는 각각 마지막 실제 입력 세션을 기억한다. 같은 회원 다른 탭에서 실제 입력이 오면 소유자가 바뀐다. 이전 탭의 종료·CLEAR로 새 탭의 위치를 지우지 않는다. 포커스는 탭이 보이고 활성일 때만 동일 값 5초 간격 갱신을 허용한다. 실제 입력은 refresh=false, 동일 값 유지 신호는 refresh=true다. 서버는 소유 세션·대상 일치·유효 기간 안에서만 갱신하고, CLEAR 갱신이나 소유권을 잃은 탭의 갱신은 버린다. 커서는 마지막 수신 3초, 포커스는 15초가 지나면 숨긴다. 연결 교체·로그아웃 시 폐기한다. 늦은 포커스가 이동 전 dayId를 가리키면 표시하지 않는다.
5. 두 신호 모두 메모리에만 두며 opId, roomSeq, planRevision, 이력, 개인 보관본을 만들지 않는다. 신규 접속자는 다음 입력까지 기본 접속 상태를 본다. 지도 좌표와 포커스를 결합해 타인이 정확히 어느 방문을 보는지 추측하지 않는다.

### 8.3 날짜와 편집 명령의 경계

| 사용자 의도 | 명령과 서버 처리 | 경합·실패 |
|---|---|---|
| 다른 날 보기 | `readPlan?anchorDayId`에 해당하는 GET. 일자는 첫날부터 7개 단위로 묶는다. 첫 로드의 summary로 전체 날짜와 dayId를 안다 | 스크롤·선택은 쓰기 0건. 기간 변경으로 없어진 dayId는 새 summary를 받아 가장 가까운 날짜로 이동 |
| 일정을 통째로 미루기 | OWNER가 단독 `shiftRange(startDate)` 전송. 기존 길이, dayId, 방문, 구간, 시각, 순서를 보존한다. 날짜를 늦출 때 마지막 날부터, 앞당길 때 첫날부터 한 행씩 갱신해 UNIQUE 충돌을 피한다 | 정확한 baseRevision과 metaVersion, expectedDayVersions는 빈 객체. 영향 날짜에 활성 임대가 있으면 409. 모든 dayVersion과 metaVersion을 한 번 올린다 |
| 앞뒤 기간 조정 | OWNER가 단독 `resizeRange` 전송. 달력 날짜의 교집합은 기존 ID를 유지한다. 신규 날짜는 빈 날이다. 제거되는 모든 일자의 버전을 검사한다 | 비어 있지 않은 날만 별도 삭제 확인. 활성 임대가 있는 제거는 거절한다. 서로 겹치지 않는 기간은 일정 전체 삭제 가능성을 명시하고 ‘그대로 옮기기’를 먼저 제안한다 |
| 하루에 더 넣기 | 빈 날은 양쪽 anchor·구간 모두 null. 당일 마지막에 넣으면 after만 지정. 중간 삽입 시 기존 직행 구간을 제거하고 새 두 구간을 받는다 | 동시에 같은 빈 날에 추가하면 먼저 확정된 방문 뒤에 넣을지 재확인한다. 서로 다른 날의 독립 작업은 관련 버전이 맞으면 둘 다 성공한다 |
| 당일 순서 변경 | 첫 방문 두 곳이 각 40분이면 10:00과 11:00 슬롯을 유지한다. 원본 구간 제거 후 새 인접 쌍을 만든다 | 체류가 달라지거나 새 구간이 미정이면 시각 변동을 미리 보여 준다. 암묵적 고정 시각을 생성하지 않는다. 고정 시각 변경 동의 전까지 제출 금지 |
| 날짜 사이 이동 | 출발·도착 양쪽 버전과 이동 방문 버전을 검사한다. 방문 ID, 지출, 메모를 유지하고 양쪽 합계와 새 경로를 한 번에 확정한다 | 한쪽만 유효해도 부분 반영하지 않는다. 양방향 교차 이동은 같은 dayId 잠금 순서로 실행한다 |

`resizeRange`는 새 날짜와 제거 날짜를 모두 changedDayIds에 담는다. 각 60일이 완전히 다르면 합집합이 **120개**다. HTTP 영수증·changes·WS 스키마를 함께 수정했다. 이 경우 WS 4KB 한도를 넘으면 해당 연결에 작은 PLAN_HEAD만 보내고 HTTP changes로 복구한다. 메타 변경은 항상 전체 summary와 주 경계를 다시 계산한다. 방문·메모 편집이 다른 주의 정보까지 덮지 않도록 읽은 revision을 주별로 기록한다.

### 8.4 미리보기에서 확정까지

1. 사용자가 놓을 위치를 정한 뒤 `POST /api/v1/trip-plans/{planId}/preview`에 방문·구간 Command를 보낸다. 드래그 중 매 프레임 전송하지 않는다. 미리보기는 읽기 전용 일관 스냅샷에서 권한, 임대, 버전과 시간 계산을 실제 명령과 같은 함수로 검사한다. 행 잠금·영수증·이벤트·버전 증가가 없다.
2. 응답은 `atRevision`과 영향 날짜별 방문 시각·합계다. visitKey는 기존 stopId 또는 추가 중 clientId다. 변경 전후 차이를 표시한다. 409는 최신 날짜를 재조회하고 422는 입력을 유지한다. 응답을 예약이나 잠금으로 취급하지 않는다.
3. 동일 내용으로 확정하면 같은 opId의 원래 Command를 `/commands`로 전송한다. 서버가 다시 검사한다. 미리보기 이후 관련 값이 바뀌었으면 409로 돌아온다. 새 의도는 새 opId다. 응답 유실 시에는 미리보기를 다시 하지 않고 확정 요청을 그대로 재시도한다.
4. 메모 쓰기는 memoVersion과 planRevision만 증가시킨다. affected dayId를 changedDayIds에 반드시 넣고 해당 주의 상세와 검토를 무효화한다. dayVersion만으로 캐시가 최신이라고 판단하지 않는다. 적용 완료를 저장할 때는 메모를 포함한 전체 planRevision을 확인한다.

### 8.5 화면과 계약이 어긋나는 지점

- **S35 변경 기록과 복원**. 최근 20건은 현재 revision R에서 `after=max(0,R-20)`로 읽고 R까지만 역순 표시한다. 다음 페이지는 가장 오래된 번호 직전까지 같은 방식으로 읽는다. P0는 작성자·시간·종류·날짜만 보여 준다. [복원 시안](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=58-1615)의 최초 추천 원본은 trip_events로 복구할 수 없다. P1 별도 승인 후 추천 채택 시점의 `(plan_id,day_id,source_revision,schema_version,snapshot)` 기준본을 방 수명 동안 보관한다. 복원 전 추가·삭제·메모 유실을 비교하고 OWNER 재확인, 임대 검사, 최신 버전 확인 후 새 변경으로 기록한다. 다른 날로 이동한 방문은 자동 복제하지 않는다. 기준본 없는 날은 복원 불가. 이번 18개 API에서 복원은 제외한다.
- **S40~43 보관과 일기**. Stop.thumbnailUrl과 목록 coverUrl은 공개 이미지 없으면 null, 표지는 날짜·순서상 첫 유효 이미지다. 서명 URL 자체를 영속화하지 않는다. 목록은 현 버전의 성공한 일기 우선, 없으면 최근 작업의 jobId·state와 계정 단위 diaryRemaining을 한 번에 제공한다. 기능 비활성은 null, 0은 소진이다. 작업 중복을 막기 위해 보관 버전을 잠근 뒤 동일 버전의 진행·성공 작업이 있으면 기존 작업을 열고 새 차감을 금지한다. 재생성이 필요하면 별도 정책을 합의한다. 성공은 네 장에 각 500~900자, 그 외 result는 null이다.
- **S01C 당일 알림**. 저장한 일정의 서울 날짜와 시각이 확정된 방문만 화면에 보여 준다. 실제 방문을 판정하지 않는다. 푸시 동의·기기 등록·변경 및 취소 시 예약 폐기 계약이 생기기 전 ‘10분 전 알림’은 노출하지 않는다.
- **S39 실행 취소**. 이동은 최신 이웃과 버전에 대한 역방향 이동이다. 삭제 취소는 원본 장소·체류·비용·메모를 명시해 새 방문으로 추가한다. 삭제된 ID를 부활시키지 않는다. 현재 권한과 이웃이 맞지 않으면 자동 삽입을 중단한다.

- **S03·S03B 직접 장소**. 현재 Custom은 이름·유형·좌표만 영속화한다. 이전 PRD의 독립적인 주소 메모, 태그, 임의 대표 이미지 변경은 이번 계약에 없다. 유형별 기본 이미지를 쓰고 주소 입력은 위치 탐색용으로 표시한다. 별도 보존이 필요하면 공동 공개 범위와 길이를 정한 뒤 DB와 DTO를 같이 확장한다. 숙소의 체크인과 다음 날 출발은 별개 방문으로 두고 밤 시간을 이동으로 더하지 않는다.

### 8.6 재현 방법

[검증 스크립트](../../../../planning/map-collab/planner-draft/verify.py)는 PyYAML, jsonschema, openapi-spec-validator가 있는 Python 환경에서 `python3 docs/planning/map-collab/planner-draft/verify.py`로 실행한다. [예시](../../../../planning/map-collab/planner-draft/examples.json)의 C1.before와 C1.after는 동일한 2일 여행의 41·42 버전이다. placeId와 좌표는 목업 전용이다. shift와 resize는 같은 시작 상태에서 각각 실행하고 emptyDay는 빈 3일차가 있는 별도 상태에서 시작한다. OpenAPI 예시는 호출별 독립 예시다. 이 검사는 스키마와 샘플의 연속성을 확인한다. 서버 원자성, WS 전달, 기기 렌더링은 실서비스 코드에서 별도로 측정한다.

<a id="viewport-be"></a>

## 9. 지도마루와 플래너가 함께 쓰는 공간 조회

**먼저 FE에서 한 번의 지도 이동이 여러 조회로 번지는 문제를 해결한다.** 이후 같은 요청을 기존 격자, 고정 사각 격자, H3에 각각 넣어본다. 새 집계기 채택은 검증 뒤에 결정한다. 이번 제안은 지도 정보 조회 내부의 변경 후보로, 플래너 18개 API나 운영 DB를 바꾸지 않는다. [FE 동작과 C17~C22](../../../../planning/map-collab/journey-planner-fe.md#viewport-fe)로 함께 검증한다.

### 9.1 조회와 공동 편집의 경계

| 사용자가 하는 일 | 데이터 기준과 처리 |
|---|---|
| 지도 도구에서 주변 장소 열기 | [MAP-F001·004](../../../../specs/traceability/fe-be-traceability-matrix.md)의 장소 탐색을 [지도 정보 v1](../../../../contracts/openapi/map-info.openapi.yaml)의 `getMapInfoViewport`로 연결한다. 공개 카탈로그의 `snapshotId`로 일관성을 잡는다. |
| 온기 보기 | MAP-F002의 혼잡도는 독립 레이어다. 카탈로그의 장소 수를 방문객 수로 표시하지 않는다. 온기 데이터가 없는 구역은 정보 없음으로 둔다. |
| 동료와 같은 지도를 보기 | 일정은 `planRevision`, 커서는 방 WS에서 관리한다. 커서 좌표를 지도 조회 중심으로 사용하지 않는다. 공개 읽기 캐시에 방 ID, 메모, 예산, 회원별 선택을 넣지 않는다. |
| 지도에서 2일차에 담기 | `PLACE.placeId`는 projection의 `public_id`다. 집계 ID나 DB UUID는 받지 않는다. 현재 공개 장소로 다시 검증하고 `previewPlan` → `editPlan(addVisit)`에서 대상 dayId와 이웃·버전·멱등성 규약을 적용한다. 같은 장소를 다른 날 방문할 때는 별도 stopId를 발급한다. |

예시 요청은 `GET /api/v1/map/info/viewport?bbox=127.13,35.80,127.17,35.83&zoomLevel=6&category=HANOK&language=ko-KR&limit=60`이다. 좌표는 서·남·동·북 순서다. 부분 교차 시 서비스 영역(동경 120~132°, 북위 30~45°)으로 잘라 `servedBbox`를 반환하고, 비교차 또는 잘못된 범위는 400이다. `regionCode`는 선택 조건이다. 아래 만료 처리 합의 후 첫 조회는 최신 공개본, 연속 탐색은 반환된 유효한 `snapshotId`를 지정한다. 409면 한 번만 최신본으로 다시 읽고, 503이면 기존 일정은 유지한다. 공개 조회의 409와 일정 편집의 버전 충돌은 복구 동작이 다르다.

**P0 선행 수정 제안 · 공개본 만료**. OpenAPI에는 409가 있지만 현재 JDBC는 요청 UUID가 활성 공개본과 다르면 IllegalStateException을 던지고 [컨트롤러](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/map/viewport/MapInfoViewportController.java)는 이를 503으로 매핑한다. 반대로 캐시의 snapshotMatches는 명시된 ID와 저장된 ID가 같으면 활성 여부를 다시 보지 않는다. 같은 요청이 캐시 유무에 따라 다른 결과를 낼 수 있다.

1. 형식이 잘못된 UUID는 400이다. 유효한 ID를 지정하면 요청 시작 시 활성 공개본을 확인한다. 활성본이 있는데 요청 ID와 다르면 캐시 적중 여부와 무관하게 409 SNAPSHOT_EXPIRED를 반환한다. 활성본 자체가 없거나 DB 확인 실패·시간 초과이면 503 CATALOG_UNAVAILABLE이다. 이때 오래된 캐시로 409를 덮지 않는다.
2. 확인한 revision을 한 조회 안에서 고정한다. 발행 교체로 해당 데이터를 읽을 수 없게 되면 활성본을 다시 확인해 만료와 장애를 구분한다. 같은 revision임이 확인된 경우에만 이후 집계 장애 시 STALE을 허용한다. 키에 지정된 revision과 실제 응답 revision이 다르면 저장하지 않는다.
3. C21에서 R1 적재 → R2 발행 → R1 명시 요청을 캐시 적중·미스로 각각 실행한다. 둘 다 409, ID를 뺀 후속 조회는 R2, DB 단절은 503이어야 한다. FE에서 snapshotId 전송을 켜기 전 실제 Spring 통합 테스트로 확인한다.

[현행 JDBC](../../../../../adapters/persistence-jdbc/src/main/java/com/yrootlab/onmaru/persistence/catalog/JdbcMapViewportQueryRepository.java) 기준으로 Kakao 레벨 1~5는 PLACE 우선, 6~7은 CLUSTER, 8~10은 DISTRICT, 11~14는 REGION이다. 개별 장소가 `min(limit,60)`을 넘으면 묶고 행정구역도 상한과 결과에 따라 더 넓은 단위 또는 묶음으로 전환한다. CLUSTER 응답 안에 장소가 하나인 셀은 PLACE로 온다. 화면은 각 `item.type`을 읽는다.

### 9.2 다섯 단계의 변경과 검증

| 단계 | 구현 후보 | 통과 조건 |
|---|---|---|
| 1. 발행 시 공간 키 생성 | [V036](../../../../../apps/spring-api/src/main/resources/db/migration/baseline/V036__495_map_info_read_projections.sql)의 장소·분류 projection과 GiST 유지. 비교군 C만 공개본별 보조 테이블에 셀을 미리 계산한다. | 활성 좌표와 키의 일대일 대응, 발행 시간과 추가 저장량 기록 |
| 2. 화면 안 후보 확정 | 같은 revision의 ACTIVE 장소를 bbox·지역·분류로 먼저 제한한다. 분류 포함은 EXISTS로 검사하고 장소 ID를 한 번만 센다. Point의 정확한 좌표 경계를 포함해 대조한다. | 여러 분류에 속한 장소 1건, 같은 좌표의 다른 장소 2건. 네 변의 경계 누락·외부 혼입 0 |
| 3. 줌과 밀도별 집계 | 기존 PLACE·행정구역 분기를 유지하고 CLUSTER 계산만 교체한다. 원본 후보에서 셀별 개수·평균 좌표·최소/최대 좌표·분류별 고유 장소 수를 계산한다. | 상한 이내, COMPLETE이면 `sum(items.count) = totalCountInViewport`. 다중 분류의 합을 장소 수로 사용하지 않는다. |
| 4. 중복 조회와 캐시 | 정확히 같은 요청을 처리 중이면 프로세스 내에서 한 번만 집계한다. 경계가 다른 조회에는 결과 전체를 돌려주지 않는다. | 동일 키 동시 20건에서 집계 실행 1회 목표. 공개본이 바뀌면 이전 결과 재사용 0 |
| 5. 비교 실행과 복귀 | 고정된 공개본의 요청을 격리 DB에서 재생한다. 결과 차이를 기록한 뒤 승인 시 소량의 읽기 요청으로 검증한다. | 정합성 오류 1건이라도 발생하면 후보 중단. 기존 경로로 전환하고 실험 캐시를 격리한다. |

**보조 모델 제안**. `map_place_read_projection(revision_id, place_id)` 한 행에 `map_place_cell_projection` 0~1행이 연결된다. C가 준비된 revision은 활성 장소 전부에 행이 있어야 한다. 두 UUID를 복합 PK이자 원본에 대한 복합 FK로 두고 원본 정리 시 CASCADE한다. `h3_r7, h3_r8, h3_r9`는 각각 NOT NULL인 소문자 16진 문자열로 저장한다. 발행 작업에서 유효한 셀인지, 각 해상도가 맞는지 검사한다. 인덱스 후보는 `(revision_id,h3_r8,place_id)`부터 실험한다. bbox 우선 조인에서 쓰이지 않으면 추가하지 않는다. 플래너 방문·직접 입력 장소·커서에는 이 키를 영속화하지 않는다.

발행 시 경도·위도를 읽고 [H3 latLngToCell](https://h3geo.org/docs/api/indexing/)에 **위도, 경도, 해상도** 순으로 각각 전달한다. [polygonToCells의 기본 중심점 판정](https://h3geo.org/docs/api/regions/)만 사용하면 화면 안에 장소가 있어도 중심점이 화면 밖인 셀을 놓칠 수 있다. 초기안은 PostGIS로 후보를 먼저 구하고 그 결과만 셀별로 묶는다. 과거 공개본부터 분할 적재하고 검사 완료된 revision만 C에 허용한다. 일부 키가 없을 때는 요청 전체를 A로 처리한다. 공개 카탈로그 발행과 플래너 쓰기를 실험 성공 여부에 묶지 않는다.

### 9.3 같은 API 안에서 비교할 세 가지 집계기

| 구분 | 셀 결정 규칙 | 주의할 점 |
|---|---|---|
| A · 현재 | `floor((lng-west)/step)`, `floor((lat-south)/step)`. step은 두 변 중 긴 쪽의 다음 표현 가능 값을 `floor(sqrt(limit))`로 나눈다. | 지도가 움직이면 같은 격자 번호가 다른 땅을 가리킬 수 있다. |
| B · 고정 사각형 | 원점과 줌별 간격을 고정한다. 예비 실험의 원점은 127.13, 35.80이고 간격은 첫 화면의 0.04°를 기준으로 정한다. | 실제 비교에서는 기기별로 폭을 다시 계산하지 않는다. 상한 초과 시 간격을 2배씩 넓힌다. |
| C · H3 | 레벨 1~5의 과밀 지역은 r9, 6은 r8, 7은 r7부터 시작한다. 더 넓은 레벨의 CLUSTER 대체 경로는 A를 유지한다. | 셀 수가 상한을 넘으면 r9 → r8 → r7 순으로 원 좌표에서 계산해 둔 키로 다시 묶는다. |

B는 두 번 확대 후, C는 r7에서도 넘치면 A로 돌아간다. 후보를 LIMIT으로 먼저 자르지 않는다. 집계가 완성된 뒤 항목을 안정적으로 정렬한다. 실험용 집계 ID 예시는 `cluster:h3:8:8830c43b17fffff`다. B는 간격 단계와 격자 좌표를 포함한다. FE는 ID를 문자열로만 다룬다. 같은 셀도 현재 화면에 포함된 장소로 center·bounds·count를 다시 구한다. 신규 필드나 모드를 v1에 끼워 넣지 않는다. 공개 전에는 기존 `map-zoom-v1`의 의미와 기존 앱의 ID 의존성을 회귀 검증하고, 변경이 필요하면 별도 계약으로 검토한다.

**캐시와 경합**. [기존 저장소](../../../../../modules/catalog/src/main/java/com/yrootlab/onmaru/catalog/application/query/mapinfo/CachingMapInfoViewportStore.java)와 [설정](../../../../../apps/spring-api/src/main/java/com/yrootlab/onmaru/web/map/viewport/MapInfoViewportConfiguration.java)의 기본값은 결과 256개, TTL 30초, 오류 시 추가 30초, SQL timeout 1,500ms다. 실험 키는 `전략 버전 + 확정 revision + 잘린 bbox + zoomLevel + category + regionCode + language + 유효 limit`이다. 임의 반올림을 하지 않는다. 같은 키의 대기자 한 명이 취소돼도 나머지 대기를 중단하지 않는다. 완료·실패 시 진행 중 키를 제거하고 예외를 캐시하지 않는다. 캐시 적중 때의 공개본 확인 SQL과 실제 집계 SQL을 따로 센다. 이전 공개본으로 새 요청에 응답하지 않는다. STALE은 같은 공개본의 기존 오류 허용 범위에서만 반환한다. 이후 셀 단위 캐시는 셀 전체 포함을 입증하고 같은 필터를 적용할 수 있을 때만 검토한다.

### 9.4 먼저 확인한 결과와 채택 기준

저장소 루트에서 `uv run --script docs/planning/map-collab/planner-draft/viewport_replay.py`로 [합성 실험](../../../../planning/map-collab/planner-draft/viewport_replay.py)을 실행한다. 시드 1003, 전주 부근의 균일 분포 2,400점, 0.04° × 0.03° 화면을 매번 폭의 5%만큼 동쪽으로 이동한 21개 화면이다. 분모는 연속한 두 화면에 모두 남아 있던 장소를 20번에 걸쳐 센 값이다.

| 방법 | 같은 장소의 셀 변경 | 화면당 최대 셀 | 연속 등장한 동일 키 중 구성원까지 일치 |
|---|---:|---:|---:|
| A | 7,159 / 22,730 (31.50%) | 42 | 0 / 840 |
| B | 0 / 22,730 | 48 | 688 / 902 |
| C · r8 | 0 / 22,730 | 35 | 397 / 622 |

**해석**. 고정된 키로 화면 이동 중 장소 소속을 유지할 수 있었다. H3에서도 225회는 같은 키의 구성원이 바뀌었다. 셀 크기가 서로 다르고 단일 장소의 실제 응답 ID 변환은 모델링하지 않았다. 이 수치로 DB 속도, 캐시 적중률, 실제 오버레이 재생성률을 주장할 수 없다.

**다음 측정**. FE 요청 수정을 고정한 뒤 같은 공개본·필터·경로·기기에서 전주 밀집지, 외곽, 전국, 동일 좌표 밀집, 5↔6↔7 줌 왕복을 재생한다. A/B/C의 화면당 항목 수 분포도 맞춰 비교한다. 캐시 비움·예열을 나누고 동시 사용자 1·20·50명별로 30초 예열 후 3분씩 3회 실행한다. 정확한 bbox 기준 장소 집합과 셀별 구성원을 응답 변환 전에 비교한다. 합계만 같은 누락·중복도 실패다.

- BE는 모드별 p50/p95/p99, SQL 횟수·시간, `EXPLAIN (ANALYZE, BUFFERS)`의 읽은 블록과 행 수, 응답 바이트, 동시 요청 병합률, 캐시 적중률, fallback 비율, 발행 소요·추가 용량을 기록한다. 원 좌표와 방 ID는 지표 라벨에서 제외한다.
- FE는 C17~C22와 함께 사용자 조작당 요청 수, 지도 안정화 시간, 재사용·교체한 마커 수를 기록한다. 동일 재생 구간 ID로 BE 결과와 연결한다.
- 제안 기준은 누락·중복·오래된 응답 반영 0건을 먼저 통과한 뒤, B 대비 C가 밀집 지역 p95 또는 DB 읽기 블록을 20% 이상 줄이고 다른 구간의 p95 악화가 5% 이내일 때 C를 검토하는 것이다. B도 A 대비 실사용 이득이 없으면 A를 유지한다. 이 기준과 운영 전환은 팀 승인 전이다.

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
