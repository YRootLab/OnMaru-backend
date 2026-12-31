# HTTP와 DB 계약

기존 경로와 필드 이름을 유지한다. 새 테이블, 마이그레이션, 외부 발행 이벤트는 없다.

- REQ-01. GET /api/v1/discovery/topics는 활성 revision의 6개 주제별 장소 수를 반환한다. GET /api/v1/discovery/places?limit=20은 matchingPlaceCount, facets, items, hasMore, nextCursor를 반환한다. GET /api/v1/discovery/places/{placeId}는 보이는 장소 한 곳만 대상으로 한다. 잘못된 커서 400, 미노출 상세 404, 만료된 revision 410, 조회 불가 503을 구분한다.
- selected_discovery_public_visible과 보존 revision의 승인 해시를 검사한다. READ ONLY REPEATABLE READ에서 공개 ID와 버전을 고정한다. 이름순과 역할 우선 정렬은 ID를 마지막 키로 쓴다. PostgreSQL lower와 C 정렬은 특수 유니코드에서 Java ROOT 순서와 차이가 날 수 있어 기존 커서 검증이 필요하다. 5초는 SQL 한 문장 기준이며 전체 서버 요청 보장은 아니다.
- REQ-02. Accept-Language와 locale의 처리 규칙을 유지한다. 번역 테이블 public_content_translations는 언어와 원문 지문을 기준으로 분리한다. 누락이 있는 응답은 PARTIAL 또는 UNAVAILABLE 상태다. 비공개 요청에는 작품명 번역을 새로 적용하지 않는다.
- REQ-03. 화면 언어는 ko, en, ja, zh 네 가지다. 수집 수와 목표 수는 summary와 goal에서 받는다. 분류 코드와 표시문을 분리한다.
