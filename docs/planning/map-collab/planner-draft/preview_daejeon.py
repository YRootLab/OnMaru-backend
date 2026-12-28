"""대전 로컬 지도 프리뷰 보충용. 임시 PostGIS의 활성 스냅샷에 누락된 장소만 추가한다."""
import csv
import html
import io
import re
import subprocess
import urllib.parse
import urllib.request

# 공공데이터포털 전국전통시장표준데이터, 도로명주소 기준 대전광역시
URL = "https://www.data.go.kr/data/15012894/standard.do?" + urllib.parse.urlencode(
    {"searchKeyword1": "대전광역시", "colCondition": "RDNMADR"}
)


def market_rows(page):
    for row in re.findall(r"<tr\b[^>]*>(.*?)</tr>", page, re.S):
        cols = [html.unescape(re.sub(r"<[^>]*>", "", cell)).strip()
                for cell in re.findall(r"<td\b[^>]*>(.*?)</td>", row, re.S)]
        if len(cols) < 7 or not cols[2].startswith("대전광역시 "):
            continue
        lat, lng = float(cols[5]), float(cols[6])
        if cols[0] and 36.15 < lat < 36.55 and 127.2 < lng < 127.6:
            yield cols[0], cols[2], lat, lng


def main():
    with urllib.request.urlopen(URL, timeout=15) as response:
        markets = sorted(set(market_rows(response.read().decode("utf-8"))))
    if not markets:
        raise ValueError("공공데이터포털 대전 시장 자료를 확인하세요")
    buf = io.StringIO()
    csv.writer(buf, lineterminator="\n").writerows(markets)
    sql = r"""
BEGIN;
SET LOCAL search_path=onmaru,public;
CREATE TEMP TABLE market_input(name text, address text, lat float8, lng float8);
COPY market_input FROM STDIN CSV;
""" + buf.getvalue() + r"""\.
SELECT revision_id rev FROM catalog_active_datasets WHERE dataset='kto-korean-tour' \gset
-- SEMAS의 카페 전체를 전통 찻집으로 분류하지 않는다. 한식도 업종과 상호를 함께 확인한다.
CREATE TEMP TABLE additions AS
WITH candidates AS (
    SELECT public_id, name, address, lat, lng,
           CASE WHEN category='CAFE' THEN 'TEA_HOUSE' ELSE 'KOREAN_RESTAURANT' END AS kind
    FROM planner_catalog
    WHERE active AND provider='SEMAS' AND address LIKE '대전광역시 %'
      AND ((category='CAFE' AND name ~ '전통차|찻집|다실|쌍화|한옥|전통다원|한방차')
        OR (category='FOOD' AND terms ~ '(백반한정식|국탕찌개류)$'
            AND name ~ '한정식|백반|향토|한옥|전통|한식|국밥|설렁탕|곰탕'))
    UNION ALL
    SELECT 'p-market-' || md5(name || ':' || address), name, address, lat, lng,
           'TRADITIONAL_MARKET' FROM market_input
)
SELECT gen_random_uuid() id, c.* FROM candidates c
WHERE NOT EXISTS (SELECT 1 FROM map_place_read_projection p
                  WHERE p.revision_id=:'rev' AND p.public_id=c.public_id);
INSERT INTO catalog_place_identity(id,created_at) SELECT id,now() FROM additions;
INSERT INTO map_place_read_projection
    (revision_id,place_id,public_id,name,normalized_name,status,location_geom,display_category,sort_key,summary)
SELECT :'rev',id,public_id,name,name,'ACTIVE',ST_SetSRID(ST_MakePoint(lng,lat),4326),kind,name,address
FROM additions;
UPDATE map_projection_publications SET row_count=(
    SELECT count(*) FROM map_place_read_projection WHERE revision_id=:'rev')
WHERE revision_id=:'rev' AND projection_name='map_place_read_projection';
SELECT kind,count(*) FROM additions GROUP BY kind;
COMMIT;
"""
    subprocess.run(["docker", "exec", "-i", "oni578-map-catalog", "psql", "-X",
                    "-U", "postgres", "-v", "ON_ERROR_STOP=1"], input=sql, text=True, check=True)


if __name__ == "__main__":
    main()
