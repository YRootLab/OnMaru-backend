# 공개 콘텐츠 다국어 검증 기록 (#1122)

2027-01-01, 배포 전 운영 API와 로컬 수정본을 구분해 기록한다.

## 발견한 경계

운영 GET /api/v1/discovery/places?limit=20에서 Accept-Language를 바꿔 같은 구간을 다시 조회했다.
featuredRelation.workTitle에 영어 0건, 일본어 2건(125885, 125800), 중국어 1건(126398)의 한글이 남았다.
일본어는 39개 대상 필드 중 37개가 번역됐다. 최초 관찰과 재조회에서 같은 결과지만 운영 캐시를 비우거나 실제 모델 응답을 수집하지 않았다.

AI Engine a9c2bec의 content_localization.py에서 verified_translations에 FE의 기존 작품 별칭을 넣어 세 쌍 모두 빈 결과를 재현했다.
한국어 '네 명'과 일본어 '4人', 일본어 부제에 추가된 '8人', 중국어 '两天一夜 第四季'의 한자 숫자는 숫자 목록이 일치하지 않는다.
이 경우 PublicContentLocalizer에 저장할 번역이 없어 후속 조회에도 원문이 남을 수 있다. 각 운영 요청에서 모델이 생성한 문자열은 미확인이다.

CatalogWorkTitles는 기존 KCultureDiscovery의 표기를 작품 ID와 한국어 원제, 제목 필드가 일치할 때만 적용한다.
새 작품은 원제·작품 ID를 대조하고 숫자가 달라지는 현지 제목이면 승인된 표기를 등록한다.
미등록 작품은 기존 비동기 번역과 캐시 경로를 사용한다. 첫 미스는 원문과 PARTIAL 또는 UNAVAILABLE, 후속 적중은 번역문으로 응답한다.
검증된 별칭만 사용하면 machineTranslated는 false다. 주소·가격·일정의 숫자 검증은 변경하지 않는다.
PublicContentLocalizationAdviceTests에서 캐시 없이 반복 조회, 다른 작품 ID, 원제 변경, 미등록 작품의 미스와 후속 적중을 검증한다.

## 연동별 지원 범위

- ApiLocaleFilter는 locale과 Accept-Language를 해석한다. 명시한 language가 있는 공개 콘텐츠 요청은 해당 언어를 우선한다. 홈 추천, 지도, 한옥, 장소, 오디오의 공개 GET은 PublicContentLocalizationAdvice의 경로와 필드 허용 목록에 따른다. 사용자 후기와 음원 URL은 번역 대상에서 제외한다.
- 운영 GET /api/v1/odii/stories?language=각언어&limit=1에서 ko-KR은 EXACT, en-US·ja-JP·zh-CN은 모두 FALLBACK, 반환 language는 ko-KR이다. 네 응답 모두 totalCount 3699이며 첫 storyId가 같다. 제목 번역으로 원어 음원 제공을 판단하지 않는다.
- FE SorimaruQuestionAssistant는 Accept-Language를 전송한다. /api/sorimaru/ask의 POST와 sorimaruAssistant.service.ts는 RAG 호출에 이 헤더를 전달하지 않는다. /api/sorimaru/image는 이미지 검색이다. AI 답변 4개 언어 지원은 확인되지 않았다.
- ExplorationController는 생성 본문의 locale을 사용한다. ExplorationCurationController의 일반·스트리밍 생성은 en 외에는 ko로 매핑한다. 탐색 결과 조회 시의 공개 장소 번역과 구분한다.
- 로컬 설정 키로 B551011 아래 KorService2·EngService2의 areaBasedList2와 Odii/storyBasedSyncList(ko/en/jp/cn1)를 각 1행 요청했을 때 공공데이터 오류 04가 반환됐다. JpnService2·ChsService2는 HTTP 403이었다. 운영 키의 권한과 다국어 본문 필드 호환성은 미확인이다. 원천 응답이 정상화되면 contentid, title, addr1, mapx, mapy, 페이징 및 상세 필드의 존재와 타입을 비교한다. 원천 키나 요청 URL 전체는 기록하지 않는다.

## 검증

    ./gradlew :apps:spring-api:test --tests '*PublicContentLocalizationAdviceTests' --tests '*ApiLocaleFilterTests' :adapters:tourism-api:test --tests '*TourApiUriBuilderContractTests' --tests '*OdiiHttpClientTests' --tests '*OdiiEnvelopeParserTests'

배포 후 첫 페이지의 순서가 바뀌면 작품 ID로 찾아 확인한다. 신규 작품의 원문 잔여와 번역 지연은 구분해서 기록한다.
