SET LOCAL search_path = onmaru, pg_catalog;

-- 두 글자 지역명도 후보를 좁힌다. 순서와 반복은 조회 시 strpos로 재검사한다.
CREATE FUNCTION onmaru.planner_bigrams(value text) RETURNS text[]
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
AS $$
  SELECT ARRAY(SELECT substr(value, i, 2) FROM generate_series(1, length(value)-1) AS g(i))
$$;

CREATE INDEX planner_catalog_bigrams ON planner_catalog
  USING gin (onmaru.planner_bigrams(terms)) WHERE active;
