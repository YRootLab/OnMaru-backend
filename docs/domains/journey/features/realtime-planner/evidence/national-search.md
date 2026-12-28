# 전국 한옥과 생활 장소 검색 검증

2026-12-28 · #1003 · [웹](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=348-2089) · [모바일](https://www.figma.com/design/WgsJrK8b9gKsEUJ5W1EmkH/OnMaru?node-id=348-2304)

## 첫 화면과 검색 순서

1. 지역이나 상호로 바로 찾거나, 먼저 한옥을 고른다. 한옥을 고르면 사용자의 GPS 대신 그 장소의 좌표를 쓴다. 한옥을 일정에 넣어야 식당을 검색할 수 있다는 제약은 없다.
2. 한옥은 전체 상가 검색과 별도 영역에 둔다. 상가 수가 많은 도심에서도 한옥이 밀리지 않는다. 한옥이 없는 지역은 일반 장소 결과를 먼저 열어 두고 지역 변경을 제공한다.
3. 음식·카페·숙소를 각각 500m 안에서 조회한다. 비어 있는 업종만 1km로 확장하고, 부족하면 시군구 직접 검색을 제안한다. 첫 반경의 결과와 넓힌 결과에 같은 거리 표기를 쓰지 않는다. 거리는 도보 시간이 아닌 직선거리다.
4. 사용자 선택 전에는 외부로 검색어를 보내지 않는다. 이번 검증은 온마루와 상가정보만 쓴다. 메뉴, 영업 중 여부, 리뷰 순위, 객실 예약 가능 여부는 보장하지 않는다. 전북 메뉴 대조 시안은 별도 실험이다.

## 실제 입력과 한계

- [온마루 공개 한옥 API](https://api.onmaru.site/api/v1/hanoks?limit=50) 22페이지에서 ID 중복 없이 1,080건을 읽었다. 수집일 기준으로 HANOK 계열과 한옥마을에 해당하는 HISTORIC_SITE 11건을 포함했다. 세부 카테고리 18건은 제외했다. 화성시 구 단위 매칭에 실패한 4건을 보류해 1,058건이 191개 코드에 배정됐다. 공급자 분류가 건축 양식을 보증하지 않는다.
- [소상공인시장진흥공단 상가정보](https://www.data.go.kr/data/15083033/fileData.do) 2026년 9월 전국 파일을 업종별로 가공했다. 음식 I2 중 카페 I21201을 분리하고 숙박은 I101만 포함했다. 음식 696,505행, 카페 119,065행, 숙박 76,571행이다. 업소의 현재 영업 여부나 중복 제거 후 매장 수와 다르다.
- ZIP SHA256 `c83b30e7a1d1144864a91d0e1818abf360f565972878d6e3c88d75ceafe2286a`. 16개 원본 광역 값 중 전남광주통합특별시가 합쳐져 있다. 원본의 시군구 코드 256개를 검사했다. 현재 행정구역 개수로 해석하지 않는다. `kr-11110`은 로컬에서 원본 코드에 접두사를 붙인 값이다. 운영 catalog_regions 및 상위 시 단위 매핑은 별도다.
- 같은 좌표에 업소가 여럿 있을 수 있다. 강릉 선교장 근처 리몽은 두 업종, 경주 소이한옥은 한옥과 숙박 양쪽에서 검색됐다. 표시 중복은 상호·지점·도로명·거리를 이용해 검토하고 ID를 임의 합치지 않는다. 기존 방문과 동일한 후보는 일정에 담기 전에 표시한다.

## 재현

저장소 루트에서 Python 3, curl, jsonschema와 FTS5 trigram 지원 SQLite를 쓴다. 원본 ZIP과 DB는 out 아래에만 둔다. 기존 snapshot으로 다시 실행할 때는 첫 수집을 건너뛴다.

~~~sh
Q=docs/planning/map-collab/planner-draft
mkdir -p out/semas
python3 "$Q/fetch_hanoks.py" out/semas/hanoks.json
python3 "$Q/national_catalog.py" out/semas/raw.zip out/semas/hanoks.json out/semas/national.db
python3 "$Q/check_national.py" out/semas/national.db out/semas/search-results.json
python3 "$Q/national_search.py" out/semas/national.db 18741
~~~

다른 터미널에서 다음처럼 조회한다.

~~~sh
BASE=http://127.0.0.1:18741/api/v1/planner/places
curl -fsS "$BASE/coverage?regionCode=kr-11110"
curl -fsS -H 'Content-Type: application/json' -d '{"page":1,"query":"서울 종로구 카페"}' "$BASE/catalog/search"
curl -fsS -H 'Content-Type: application/json' -d '{"page":1,"category":"CAFE","scope":{"type":"NEARBY","lat":35.8348493462,"lng":129.211676184,"radiusM":500}}' "$BASE/catalog/search"
~~~

검증한 HTTP 요청은 581건이다. 모든 코드별 coverage와 REGION, 한옥 7곳 기준 업종별 NEARBY, 거리·중복·페이지 경계, 잘못된 입력과 전국 키워드 응답을 포함한다. JSON 본문은 통합 OpenAPI의 CatalogPage, RegionCoverage, SearchFailure로 검증했다. 실측 예로 서귀포 양금석가옥의 500m 카페 결과는 0건이고 1km에서 마로니에미니골프카페가 619m로 확인됐다. 결과 파일은 조회 당시의 스냅샷이다.

## 운영 전 남은 일

로컬 전용 읽기 검증 서버다. 기존 Spring 세션·CSRF·권한·쿼터·지역 매핑·카탈로그 발행과 일정 쓰기는 연결하지 않았다. 로컬 p-semas ID를 운영 addVisit에 보내지 않는다. 반경 조회는 행정구역 경계와 수집 범위를 모두 확인할 수 없어 PARTIAL로 응답한다. 지역 FULL은 선택 분류에 행이 있는지 확인한 값이다. 자유 입력은 부분 문자열과 업종 토큰을 사용하므로 지역 제한이 필요하면 REGION을 명시한다. 서비스 적용 전에는 행정구역 별칭, 두 글자 검색 성능, 소스 간 중복과 폐업 여부를 검증하고, 서버가 발행한 placeId만 일정에 저장해야 한다.
