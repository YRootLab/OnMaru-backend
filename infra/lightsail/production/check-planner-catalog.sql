-- Run with psql -X -v ON_ERROR_STOP=1 -f ... on the API database.
BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL statement_timeout = '30s';
WITH categories(category) AS (VALUES ('HANOK'), ('FOOD'), ('CAFE'), ('STAY')),
places AS (
    SELECT category, count(*) AS active_places, count(DISTINCT region_code) AS regions
    FROM onmaru.planner_catalog WHERE active GROUP BY category
), cells AS (
    SELECT category, sum(total) FILTER (WHERE level = 3) AS l3,
           sum(total) FILTER (WHERE level = 4) AS l4
    FROM onmaru.planner_grid GROUP BY category
)
SELECT category, coalesce(active_places, 0) AS active_places, regions, l3, l4,
       CASE WHEN active_places IS NULL THEN 'EMPTY_CATALOG'
            WHEN l3 IS DISTINCT FROM active_places OR l4 IS DISTINCT FROM active_places THEN 'GRID_MISMATCH'
            ELSE 'COUNTS_MATCH' END AS diagnostic
FROM categories LEFT JOIN places USING (category) LEFT JOIN cells USING (category)
ORDER BY category;
COMMIT;
