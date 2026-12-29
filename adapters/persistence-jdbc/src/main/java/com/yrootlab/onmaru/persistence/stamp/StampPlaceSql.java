package com.yrootlab.onmaru.persistence.stamp;

/** Shared lateral lookup for the public preview and the authoritative distance check. */
final class StampPlaceSql {
    private StampPlaceSql() {}

    // V032 administrative codes and V028 stamp districts use different namespaces.
    // Only use a complete province + district prefix from the published catalog
    // when the boundary import supplied no region. Never trust client addresses.
    static final String CANDIDATE = """
            LATERAL (
                SELECT v.location, CASE
                    WHEN region.code IS NOT NULL THEN CASE
                        WHEN region.code = 'kr-datalab-11380' THEN 'kr-11-eunpyeong'
                        WHEN region.code IN ('kr-datalab-41110','kr-datalab-41111','kr-datalab-41113',
                                             'kr-datalab-41115','kr-datalab-41117') THEN 'kr-41-suwon'
                        WHEN region.code = 'kr-datalab-51150' THEN 'kr-42-gangneung'
                        WHEN region.code = 'kr-datalab-44200' THEN 'kr-44-asan'
                        WHEN region.code IN ('kr-datalab-52111','kr-datalab-52113') THEN 'kr-45-jeonju'
                        WHEN region.code = 'kr-datalab-12730' THEN 'kr-46-gurye'
                        WHEN region.code = 'kr-datalab-47170' THEN 'kr-47-andong'
                        WHEN region.code = 'kr-datalab-47130' THEN 'kr-47-gyeongju'
                        WHEN region.code = 'kr-datalab-50130' THEN 'kr-50-seogwipo'
                        ELSE region.code END
                    WHEN v.region_id IS NULL THEN CASE
                        WHEN v.address ~ '^(서울특별시|서울시|서울) +종로구( |$)' THEN 'kr-11-jongno'
                        WHEN v.address ~ '^(서울특별시|서울시|서울) +은평구( |$)' THEN 'kr-11-eunpyeong'
                        WHEN v.address ~ '^(경기도|경기) +수원시( |$)' THEN 'kr-41-suwon'
                        WHEN v.address ~ '^(강원특별자치도|강원도|강원) +강릉시( |$)' THEN 'kr-42-gangneung'
                        WHEN v.address ~ '^(충청남도|충남) +아산시( |$)' THEN 'kr-44-asan'
                        WHEN v.address ~ '^(전북특별자치도|전라북도|전북) +전주시( |$)' THEN 'kr-45-jeonju'
                        WHEN v.address ~ '^(전라남도|전남|전남광주통합특별시) +구례군( |$)' THEN 'kr-46-gurye'
                        WHEN v.address ~ '^(경상북도|경북) +안동시( |$)' THEN 'kr-47-andong'
                        WHEN v.address ~ '^(경상북도|경북) +경주시( |$)' THEN 'kr-47-gyeongju'
                        WHEN v.address ~ '^(제주특별자치도|제주도|제주) +서귀포시( |$)' THEN 'kr-50-seogwipo'
                    END
                END AS code
                FROM onmaru.catalog_place_versions v
                JOIN onmaru.catalog_active_datasets a ON a.revision_id = v.revision_id
                LEFT JOIN onmaru.catalog_regions region ON region.id = v.region_id
                WHERE v.place_id = mapping.place_id AND v.status = 'ACTIVE'
                  AND v.category IN ('HANOK','HANOK_STAY','HANOK_CAFE','HANOK_EXPERIENCE')
                  AND v.location IS NOT NULL
                ORDER BY a.activated_at DESC, v.revision_id LIMIT 1
            ) candidate ON candidate.code IS NOT NULL
            """;
}
