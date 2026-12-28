# 홈 축제 API

## `GET /api/v1/home/festivals`

홈의 진행 중·예정 축제 카드 데이터를 제공한다. TourAPI `searchFestival2`를 조회해 `eventEndDate >= 오늘`인 데이터만 반환한다. 최근 90일 내 시작한 이벤트도 검색해 진행 중 행사가 누락되지 않게 한다.

### 응답

```json
{
  "schemaVersion": "1.2",
  "items": [
    {
      "id": "2941014",
      "name": "전주 축제",
      "category": "FESTIVAL",
      "lat": 35.815,
      "lng": 127.153,
      "addr": "전북 전주시 완산구 태조로 44",
      "thumbnailUrl": "https://example.com/festival.jpg",
      "eventStartDate": "20261201",
      "eventEndDate": "20261230"
    }
  ]
}
```

- 최대 50개를 시작일 오름차순으로 반환한다.
- 필수 데이터가 없거나 날짜가 유효하지 않은 항목은 제외한다.
- 운영 인스턴스 내에서 날짜별 결과를 1시간 캐시한다. 캐시는 단일 응답만 보관하며 Redis나 DB 상태를 추가하지 않는다.
- upstream timeout, rate limit, 권한 오류, schema drift는 `503 SERVICE_UNAVAILABLE`로 응답한다.
- 응답 헤더는 개인정보 및 오래된 데이터의 브라우저 저장을 막기 위해 기존 홈 API 정책대로 `Cache-Control: no-store`다.

### 외부 API 경계

기존 `TourApiHttpClient`의 연결/요청 timeout, 제한된 재시도, 응답 envelope 검증을 사용한다. API key는 `SecretProvider`에서 조회하며 요청 URI를 로그에 출력하지 않는다.
