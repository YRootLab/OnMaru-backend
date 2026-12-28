-- #1003 격리 검증용. 운영 Flyway에 등록하지 않는다.
BEGIN;
SET LOCAL search_path = onmaru, pg_catalog;
CREATE TABLE planner_region_coverage (
    revision_id uuid REFERENCES catalog_dataset_revisions(id),
    region_id uuid REFERENCES catalog_regions(id),
    category varchar CHECK (category IN ('HANOK','FOOD','CAFE','STAY')),
    data_as_of date NOT NULL,
    PRIMARY KEY (revision_id,region_id,category)
);
CREATE TABLE planner_place_search (
    revision_id uuid,
    place_id uuid,
    region_id uuid NOT NULL,
    category varchar NOT NULL,
    normalized_name text NOT NULL CHECK (btrim(normalized_name) <> ''),
    branch_name text,
    industry_code varchar,
    PRIMARY KEY (revision_id,place_id),
    FOREIGN KEY (revision_id,place_id) REFERENCES catalog_place_versions(revision_id,place_id),
    FOREIGN KEY (revision_id,region_id,category)
        REFERENCES planner_region_coverage(revision_id,region_id,category)
);
CREATE INDEX planner_area_idx ON planner_place_search(revision_id,region_id,category);
COMMIT;
