-- onmaru-checksum: seed-review-regions-v073-20261206
-- #865 / #877: 시드 후기의 숫자 지역 코드를 검증된 내부 코드로 복구한다.
-- 일반 회원 후기는 변경하지 않고, 매핑이 유일한 시드 후기만 갱신한다.
WITH resolved AS (
    SELECT review.id, min(region.code) AS region_code
    FROM onmaru.community_visit_reviews review
    JOIN onmaru.catalog_region_source_codes source
      ON source.provider = 'KTO_DATALAB'
     AND source.dataset = 'visitor'
     AND source.source_code = 'SIGUNGU:' || review.region_code
     AND source.valid_to IS NULL
    JOIN onmaru.catalog_regions region
      ON region.id = source.region_id AND region.active
    WHERE review.id::text LIKE '54500700-%'
      AND review.region_code !~ '^kr-'
    GROUP BY review.id
    HAVING count(DISTINCT region.code) = 1
)
UPDATE onmaru.community_visit_reviews review
SET region_code = resolved.region_code
FROM resolved
WHERE review.id = resolved.id;

INSERT INTO onmaru_registry.migration_version_reservations (
    version, reserved_for, issue_number, description
) VALUES (
    '073', 'SEED_REVIEW_REGIONS', 865,
    '시드 후기의 숫자 지역 코드를 내부 지역 코드로 복구'
) ON CONFLICT (version) DO UPDATE
SET reserved_for = EXCLUDED.reserved_for,
    issue_number = EXCLUDED.issue_number,
    description = EXCLUDED.description;
