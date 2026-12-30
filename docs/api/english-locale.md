# 영어 연결 계약

관련 작업은 #843, FE #697, AI #218입니다.

공개 화면은 /en/...이며 API는 /api/v1/...을 유지합니다. FE가 Accept-Language: en을 전달하고 EventSource는 locale=en 쿼리를 사용합니다. locale 쿼리가 헤더보다 우선합니다.

기존 language 기반 오디오·지도 API는 language가 없으면 en-US로 연결합니다. 명시한 language는 우선합니다. 오디오 API의 languageStatus=FALLBACK은 실제 한국어 원문 대체를 뜻합니다. 운영에서 영어 원문 데이터가 확보됐다는 의미는 아닙니다.

새 여정은 locale=en-US를 허용합니다. 큐레이션 GET과 SSE는 locale=en을 AI Engine에 전달하며 양쪽 캐시는 run과 locale을 함께 사용합니다. 영어 UI에서 한국어 고유명사와 원문 설명은 유지하고 원문 대체 안내를 제공합니다. AI 응답의 contentLanguage는 생성 서술의 언어이며 출처의 언어를 의미하지 않습니다.

AI 내부 계약은 locale=ko/en을 선택 값으로 받으며 기본값은 ko입니다. 영어 프롬프트는 승인된 placeId와 순서를 보존하고 근거를 영어로 설명합니다. 언어 선택은 권한과 장소 정합성을 바꾸지 않습니다.

남은 다국어 범위는 TourAPI 영문 서비스 승인·수집과 Odii 영어 원문 수집, 일본어·중국어 생성 연결입니다. 이 배포로 #843 전체가 완료되지는 않습니다.

