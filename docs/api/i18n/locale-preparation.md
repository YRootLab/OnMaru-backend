# API locale 수용 준비 (#843)

API 요청은 `locale` query를 우선하고, 없으면 `Accept-Language`의 품질값을 따른다. 지원 언어는 ko/en/ja/zh이며 지역 태그는 기본 언어로 정규화한다. 지원하지 않는 query 또는 잘못된 헤더는 ko로 처리한다.

`ApiLocaleFilter.ATTRIBUTE`는 요청 범위의 희망 언어다. 현재 데이터 번역이나 AI 프롬프트 변경을 의미하지 않는다. 응답에 번역 완료를 뜻하는 Content-Language를 추가하지 않는다. 기존 Odii `language` query 계약도 변경하지 않는다.

## 남은 공급자 조사

TourAPI 언어별 서비스의 현재 주소·키 권한·필드 호환성과 Odii 언어별 콘텐츠 제공 범위는 아직 검증하지 않았다. 구형 Service1 주소를 그대로 도입하지 않는다. 실제 문서 및 제한된 검증 호출로 확인한 후 별도 구현한다. 이번 변경만으로 #843 전체를 닫지 않는다.
