# 다음에 할 일

## 운영 환경에서 확인

- [ ] [#865 인기 지역 후기 수](https://github.com/YRootLab/OnMaru-backend/issues/865) 운영 DB에 지역 코드 보정 마이그레이션이 적용됐는지 확인한다. `GET /api/v1/home/popular-regions`의 서울·전북 후기 수를 DB 집계와 대조하고 미분류 후기의 원인을 확인한다.
- [ ] [#884 AI 여정 검색](https://github.com/YRootLab/OnMaru-backend/issues/884) V061 적용과 AI 엔진 배포 버전을 확인한다. 로그인 후 결과가 있는 검색과 빈 검색을 각각 실행해 장소 카드 순서, 추천 근거, 빈 결과 사유와 SSE 단계별 건수를 턴 조회 응답과 대조한다.

## 개발 및 설계

- [ ] [#843 다국어 지원](https://github.com/YRootLab/OnMaru-backend/issues/843) TourAPI 영어·일본어·중국어 서비스별 이용 권한과 응답을 확인한다. 요청 언어를 AI까지 전달하고 번역이 없을 때 표시할 언어를 정해 네 언어로 검증한다.
- [ ] [#867 CI 최적화](https://github.com/YRootLab/OnMaru-backend/issues/867) 변경 영향 테스트 선정 기준과 수집기 데이터 형식을 맞춘다. 동일 커밋에서 전체 테스트와 선택 테스트를 실행해 누락 여부와 소요 시간을 비교하고 실제 작업량 기준 측정 결과를 Grafana에서 확인한다.
- [ ] [#1003 공동 여정 설계](https://github.com/YRootLab/OnMaru-backend/issues/1003) 데스크톱과 모바일 지도에서 날짜별 장소 추가와 순서 변경 흐름을 Figma로 설계한다. 공동 편집 결과를 저장된 여정에 연결하는 데 필요한 API 변경안을 정리한다.

## 별도 협의 후 결정

- [ ] [#578 Redis 도입 조건](https://github.com/YRootLab/OnMaru-backend/issues/578) PostgreSQL과 현재 메모리 캐시로 충족하기 어려운 요구가 생기면 도입 기준과 운영 비용을 논의한다. 합의 전까지 도입을 보류한다.
