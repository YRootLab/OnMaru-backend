# 공개 관광 텍스트 현지화 (#843)

화면 문구는 프론트엔드에서 번역한다. 공개 관광 데이터는 요청 언어에 맞춰 표시용 이름·소개·주소·지역·카테고리를 번역한다. 한국어(ko)는 원문을 사용하며 영어(en), 일본어(ja), 중국어 간체(zh)를 지원한다. 예를 들어 language=ja-JP 또는 Accept-Language 헤더로 일본어를 요청할 수 있다.

- 범위: home curated-courses/course-categories/trending-sounds/popular-sounds/popular-regions/festivals, hanoks 및 공개 discover/places·odii/stories·map/info 목록/상세.
- 회원·관리자·인증·공동편집·사용자 후기 API는 제외한다. 예외적으로 저장한 장소 목록에서는 검증된 PLACE의 name·regionName만 현지화하고 회원 정보나 사용자 문구는 보내지 않는다. audio URL, 원천 language·languageStatus, ID, 좌표, 날짜, 페이지 cursor, 출처는 변경하지 않는다.
- 원문 공공데이터만 내부 content.localize:write 권한으로 AI Engine에 보낸다. 검색이나 새로운 사실 생성을 허용하지 않는다. 숫자 변경·한글 잔류·알 수 없는 출력 키는 검증에서 제외한다.
- source hash는 원문과 대상 언어, 프롬프트 버전을 포함한다. V085에서 언어 제약을 확장한 영구 캐시와 프로세스 내 캐시를 사용한다. 모델 호출은 최대 4개 동시, 배치별 최대 48개/24,000자, 응답별 최대 4배치/28초다.
- 응답에 contentLocalization을 추가한다: requestedLocale=en|ja|zh, sourceLocale=ko, status=COMPLETE/PARTIAL/UNAVAILABLE, translatedFields, totalFields, machineTranslated.
- 일부 번역 실패 시 원문과 PARTIAL/UNAVAILABLE을 보존한다. 원천 오디오가 한국어이면 번역된 제목이 영어여도 원천 음성 언어를 영어라고 표시하지 않는다.
- Content-Language 및 Vary: Accept-Language를 설정한다. 명시적 language=ko-KR는 영어 헤더보다 우선한다.
- 기존 한국어 클라이언트 응답에는 추가 번역 호출이나 구조 변경이 없다.

영어 TourAPI/ODII 원문 수집과 대응 ID 매핑은 공식 원천 확장으로 계속 추적한다. 본 기능은 원천에 없는 관광 사실을 보완하는 RAG/검색이 아닌, 이미 공개된 원문 텍스트의 기계 번역이다.

