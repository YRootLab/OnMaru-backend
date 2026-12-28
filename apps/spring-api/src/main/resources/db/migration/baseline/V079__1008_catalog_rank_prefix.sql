SET LOCAL search_path = onmaru, pg_catalog;

-- Same priority as ORDER BY (category='HANOK') DESC. Only the bounded probe uses this expression.
CREATE INDEX planner_catalog_rank_prefix ON planner_catalog
    ((CASE WHEN category='HANOK' THEN 0 ELSE 1 END), name, public_id)
    WHERE active;
