\set ON_ERROR_STOP on
BEGIN;
CREATE TEMP TABLE seed_target ON COMMIT DROP AS
SELECT id, member_id, place_id, public_place_id
FROM onmaru.community_visit_reviews
WHERE id IN (SELECT ('54500700-0000-4000-9000-' || lpad(n::text, 12, '0'))::uuid FROM generate_series(501,2500) n)
  AND member_id IN (SELECT ('54500700-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid FROM generate_series(56,205) n);

WITH resolved AS (
SELECT projection.public_id, projection.place_id, min(region.code) AS code
FROM onmaru.map_place_read_projection projection
JOIN onmaru.catalog_active_datasets active ON active.revision_id = projection.revision_id
LEFT JOIN onmaru.catalog_region_source_codes src
  ON src.provider = 'KTO_DATALAB' AND src.dataset = 'visitor' AND src.valid_to IS NULL
 AND src.source_code = 'SIGUNGU:' || CASE
     WHEN projection.sigungu_code = '36110:36110' THEN '36110'
     WHEN projection.sigungu_code ~ '^[0-9]{2}:[0-9]{1,3}$'
       THEN split_part(projection.sigungu_code, ':', 1) || lpad(split_part(projection.sigungu_code, ':', 2), 3, '0')
     WHEN projection.sigungu_code ~ '^[0-9]{5}$' THEN projection.sigungu_code END
JOIN onmaru.catalog_regions region
  ON (region.id = src.region_id OR region.code = projection.sigungu_code)
 AND region.active AND region.level = 'SIGUNGU'
JOIN onmaru.catalog_regions parent
  ON parent.id = region.parent_id AND parent.active AND parent.level = 'SIDO'
GROUP BY projection.public_id, projection.place_id
HAVING count(DISTINCT region.code) = 1
)
UPDATE onmaru.community_visit_reviews r SET region_code = resolved.code
FROM seed_target t JOIN resolved ON resolved.public_id = t.public_place_id AND resolved.place_id = t.place_id
WHERE r.id = t.id AND r.region_code IS DISTINCT FROM resolved.code;

UPDATE onmaru.community_visit_reviews r SET text = '[예시] ' || r.text
FROM seed_target t WHERE r.id = t.id AND r.text NOT LIKE '[예시] %';

WITH names AS (
    SELECT row_number() OVER (ORDER BY md5(a || b), a, b) + 55 AS n, a || ' ' || b AS nickname
    FROM unnest(ARRAY['고요한','다정한','느긋한','포근한','푸른','따뜻한','잔잔한','소담한','정겨운','맑은']) a
    CROSS JOIN unnest(ARRAY['마루','돌담','달빛','찻잔','들꽃','나들이','물결','소나무','대나무','처마','차향','꽃길','담장','구름','한지']) b
)
UPDATE onmaru.identity_member_profiles p SET display_name = names.nickname
FROM names WHERE p.member_id = ('54500700-0000-4000-8000-' || lpad(names.n::text, 12, '0'))::uuid
 AND p.member_id IN (SELECT member_id FROM seed_target) AND p.display_name ~ ' [0-9]+$';

SELECT r.region_code, count(*) FROM onmaru.community_visit_reviews r JOIN seed_target USING (id)
GROUP BY r.region_code ORDER BY count(*) DESC;
COMMIT;
