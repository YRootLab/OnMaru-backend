SET LOCAL search_path = onmaru, pg_catalog;
-- 기존 방은 MAP으로 유지한다. 플랜 생성과 같은 트랜잭션에서만 PLANNER로 전환한다.
ALTER TABLE map_rooms
  ADD COLUMN room_kind text NOT NULL DEFAULT 'MAP',
  ALTER COLUMN expires_at DROP NOT NULL,
  ADD CONSTRAINT map_room_lifetime_ck CHECK (
    (room_kind='MAP' AND expires_at IS NOT NULL)
    OR (room_kind='PLANNER' AND expires_at IS NULL)
  ),
  ADD CONSTRAINT map_room_kind_uk UNIQUE(id,room_kind);

CREATE TABLE trip_plans (
  id uuid PRIMARY KEY,
  room_id uuid NOT NULL UNIQUE,
  room_kind text GENERATED ALWAYS AS ('PLANNER'::text) STORED,
  FOREIGN KEY(room_id,room_kind) REFERENCES map_rooms(id,room_kind) ON DELETE CASCADE,
  title text NOT NULL CHECK (btrim(title) <> ''),
  start_date date NOT NULL, end_date date NOT NULL,
  time_zone text NOT NULL DEFAULT 'Asia/Seoul' CHECK (time_zone = 'Asia/Seoul'),
  palette text[] NOT NULL DEFAULT ARRAY['TANGERINE','INDIGO','JADE','PLUM','OCHRE','ROSE','SEA'],
  revision bigint NOT NULL DEFAULT 1 CHECK (revision > 0),
  meta_version bigint NOT NULL DEFAULT 1 CHECK (meta_version > 0),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (end_date - start_date BETWEEN 0 AND 59),
  CHECK (cardinality(palette)=7 AND array_ndims(palette)=1 AND array_position(palette,NULL) IS NULL
         AND palette <@ ARRAY['TANGERINE','INDIGO','JADE','PLUM','OCHRE','ROSE','SEA'])
);

CREATE TABLE trip_days (
  id uuid PRIMARY KEY,
  plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  service_date date NOT NULL,
  day_version bigint NOT NULL DEFAULT 1 CHECK (day_version > 0),
  UNIQUE(plan_id,id), CONSTRAINT trip_service_date_uk UNIQUE(plan_id,service_date) DEFERRABLE INITIALLY IMMEDIATE
);

CREATE TABLE trip_custom_places (
  id uuid PRIMARY KEY, plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  name varchar(80) NOT NULL CHECK (btrim(name) <> ''),
  kind text NOT NULL CHECK(kind IN ('HANOK','FOOD','CAFE','STAY','SIGHT','OTHER')),
  lat numeric(9,6), lng numeric(9,6),
  CHECK ((lat IS NULL) = (lng IS NULL)),
  CHECK (lat BETWEEN -90 AND 90 AND lng BETWEEN -180 AND 180),
  UNIQUE(plan_id,id)
);

CREATE TABLE planner_catalog (
    public_id varchar PRIMARY KEY CHECK(public_id ~ '^p-[a-z0-9]+(-[a-z0-9]+)*$' AND public_id NOT LIKE 'p-ext-%'),
    revision_id uuid NOT NULL, provider text NOT NULL CHECK(provider IN ('ONMARU','SEMAS')),
    category text NOT NULL CHECK(category IN ('HANOK','FOOD','CAFE','STAY')),
    data_as_of date NOT NULL, name text NOT NULL, address text NOT NULL, region_code text NOT NULL,
    lat double precision NOT NULL CHECK(lat BETWEEN -90 AND 90),
    lng double precision NOT NULL CHECK(lng BETWEEN -180 AND 180),
    terms text NOT NULL, active boolean NOT NULL DEFAULT true
);
CREATE INDEX planner_catalog_region ON planner_catalog(region_code,category,name,public_id) WHERE active;
CREATE INDEX planner_catalog_geo ON planner_catalog(lat,lng) WHERE active;
CREATE TABLE planner_grid (
    level integer NOT NULL CHECK(level IN (3,4)), category text NOT NULL,
    cell_id text NOT NULL, lat double precision NOT NULL, lng double precision NOT NULL,
    total integer NOT NULL CHECK(total>0), PRIMARY KEY(level,category,cell_id)
);

CREATE TABLE trip_stops (
  id uuid PRIMARY KEY, plan_id uuid NOT NULL, day_id uuid NOT NULL,
  position integer NOT NULL CHECK(position > 0),
  place_public_id varchar REFERENCES planner_catalog(public_id),
  custom_place_id uuid,
  catalog_revision_id uuid, catalog_provider text, catalog_category text, catalog_data_as_of date,
  CONSTRAINT trip_snapshot_ck CHECK (
    (place_public_id IS NULL AND num_nonnulls(catalog_revision_id,catalog_provider,catalog_category,catalog_data_as_of)=0)
    OR (place_public_id IS NOT NULL AND catalog_revision_id IS NOT NULL AND catalog_data_as_of IS NOT NULL
        AND NULLIF(btrim(catalog_provider),'') IS NOT NULL AND NULLIF(btrim(catalog_category),'') IS NOT NULL)),
  catalog_name text, catalog_lat numeric(9,6), catalog_lng numeric(9,6),
  stay_min integer NOT NULL CHECK(stay_min BETWEEN 1 AND 1440),
  fixed_start_min integer CHECK(fixed_start_min BETWEEN 0 AND 1439),
  cost_krw bigint CHECK(cost_krw BETWEEN 0 AND 999999999),
  stop_version bigint NOT NULL DEFAULT 1 CHECK(stop_version > 0),
  FOREIGN KEY(plan_id,day_id) REFERENCES trip_days(plan_id,id) ON DELETE CASCADE,
  FOREIGN KEY(plan_id,custom_place_id) REFERENCES trip_custom_places(plan_id,id) DEFERRABLE INITIALLY DEFERRED,
  -- 등록된 외부 온기 장소도 일정에 직접 연결하지 않는다. 다른 출처의 사용권은 서비스에서 확인한다.
  CONSTRAINT trip_catalog_source_ck CHECK (place_public_id NOT LIKE 'p-ext-%'),
  CHECK (num_nonnulls(place_public_id,custom_place_id)=1),
  CHECK ((place_public_id IS NOT NULL AND catalog_name IS NOT NULL AND btrim(catalog_name)<>''
          AND catalog_lat IS NOT NULL AND catalog_lng IS NOT NULL)
      OR (place_public_id IS NULL AND num_nonnulls(catalog_name,catalog_lat,catalog_lng)=0)),
  CHECK(catalog_lat BETWEEN -90 AND 90 AND catalog_lng BETWEEN -180 AND 180),
  UNIQUE(day_id,id), UNIQUE(day_id,position) DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX trip_stops_catalog_idx ON trip_stops(place_public_id) WHERE place_public_id IS NOT NULL;
CREATE INDEX trip_stops_custom_idx ON trip_stops(plan_id,custom_place_id) WHERE custom_place_id IS NOT NULL;

CREATE TABLE trip_legs (
  day_id uuid NOT NULL,
  from_stop_id uuid PRIMARY KEY, to_stop_id uuid NOT NULL UNIQUE,
  mode text NOT NULL CHECK(mode IN ('WALK','CAR','TRANSIT','BUS','SUBWAY')),
  travel_min integer CHECK(travel_min BETWEEN 0 AND 1440),
  CHECK(from_stop_id <> to_stop_id),
  FOREIGN KEY(day_id,from_stop_id) REFERENCES trip_stops(day_id,id) ON DELETE CASCADE,
  FOREIGN KEY(day_id,to_stop_id) REFERENCES trip_stops(day_id,id) ON DELETE CASCADE
);
CREATE INDEX trip_legs_day_idx ON trip_legs(day_id);

CREATE TABLE trip_memos (
  stop_id uuid PRIMARY KEY REFERENCES trip_stops(id) ON DELETE CASCADE,
  body varchar(240) CHECK(body IS NULL OR btrim(body)<>''),
  memo_version bigint NOT NULL CHECK(memo_version > 0)
);
CREATE TABLE trip_leases (
  stop_id uuid PRIMARY KEY REFERENCES trip_stops(id) ON DELETE CASCADE,
  holder_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  session_id uuid NOT NULL REFERENCES map_room_sessions(id) ON DELETE CASCADE,
  lease_id uuid NOT NULL UNIQUE, expires_at timestamptz NOT NULL
);
CREATE INDEX trip_leases_session_idx ON trip_leases(session_id);
CREATE INDEX trip_leases_expiry_idx ON trip_leases(expires_at);

-- 같은 확인 요청을 중복 적용하지 않도록 영수증과 변경 이력/발행 큐를 한 행에 기록한다.
CREATE TABLE trip_events (
  plan_id uuid NOT NULL REFERENCES trip_plans(id) ON DELETE CASCADE,
  revision bigint NOT NULL CHECK(revision > 0),
  op_id uuid NOT NULL, actor_id uuid REFERENCES identity_members(id) ON DELETE SET NULL,
  kind text NOT NULL CHECK (kind IN ('create','edit','memo')),
  request_fingerprint bytea NOT NULL,
  receipt jsonb NOT NULL CHECK(jsonb_typeof(receipt)='object'),
  changed_day_ids uuid[] NOT NULL,
  meta_changed boolean NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
  published_at timestamptz, attempts integer NOT NULL DEFAULT 0 CHECK(attempts >= 0),
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(plan_id,revision), UNIQUE(plan_id,op_id)
);
CREATE INDEX trip_pending_idx ON trip_events(next_attempt_at,plan_id,revision) WHERE published_at IS NULL;

CREATE TABLE trip_exports (
  id uuid PRIMARY KEY, owner_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  source_plan_id uuid NOT NULL, current_version bigint NOT NULL CHECK(current_version>0),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(owner_id,source_plan_id), UNIQUE(owner_id,id)
);
CREATE INDEX trip_exports_list_idx ON trip_exports(owner_id,updated_at DESC,id DESC);
CREATE TABLE trip_export_versions (
  export_id uuid NOT NULL REFERENCES trip_exports(id) ON DELETE CASCADE,
  version bigint NOT NULL CHECK(version>0), source_revision bigint NOT NULL CHECK(source_revision>0),
  schema_version integer NOT NULL CHECK(schema_version>0),
  snapshot jsonb NOT NULL CHECK(jsonb_typeof(snapshot)='object'),
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(export_id,version), UNIQUE(export_id,source_revision)
);
ALTER TABLE trip_exports ADD CONSTRAINT trip_current_fk FOREIGN KEY(id,current_version)
  REFERENCES trip_export_versions(export_id,version) DEFERRABLE INITIALLY DEFERRED;
CREATE TABLE trip_export_receipts (
  owner_id uuid NOT NULL, op_id uuid NOT NULL, request_fingerprint bytea NOT NULL,
  export_id uuid NOT NULL, version bigint NOT NULL,
  PRIMARY KEY(owner_id,op_id),
  FOREIGN KEY(owner_id,export_id) REFERENCES trip_exports(owner_id,id) ON DELETE CASCADE,
  FOREIGN KEY(export_id,version) REFERENCES trip_export_versions(export_id,version) ON DELETE CASCADE
);

-- 후속 일기. 기존 journey 크레딧과 독립된 월 3회 정책을 채택할 때만 사용한다.
CREATE TABLE diary_months (
  owner_id uuid NOT NULL REFERENCES identity_members(id) ON DELETE CASCADE,
  month_kst date NOT NULL CHECK(extract(day FROM month_kst)=1),
  reserved integer NOT NULL DEFAULT 0 CHECK(reserved BETWEEN 0 AND 3),
  used integer NOT NULL DEFAULT 0 CHECK(used BETWEEN 0 AND 3),
  CHECK(used+reserved<=3), PRIMARY KEY(owner_id,month_kst)
);
CREATE TABLE diary_jobs (
  id uuid PRIMARY KEY, owner_id uuid NOT NULL, month_kst date NOT NULL,
  op_id uuid NOT NULL, request_fingerprint bytea NOT NULL, export_id uuid NOT NULL, version bigint NOT NULL,
  state text NOT NULL CHECK(state IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','EXPIRED')),
  generation integer NOT NULL DEFAULT 1 CHECK(generation>0), expires_at timestamptz NOT NULL,
  result jsonb, created_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((state='SUCCEEDED')=(result IS NOT NULL)),
  CHECK (result IS NULL OR (jsonb_typeof(result)='array' AND jsonb_array_length(result)=4)),
  UNIQUE(owner_id,op_id),
  FOREIGN KEY(owner_id,month_kst) REFERENCES diary_months(owner_id,month_kst) ON DELETE CASCADE,
  FOREIGN KEY(owner_id,export_id) REFERENCES trip_exports(owner_id,id) ON DELETE CASCADE,
  FOREIGN KEY(export_id,version) REFERENCES trip_export_versions(export_id,version) ON DELETE CASCADE
);
CREATE INDEX diary_pending_idx ON diary_jobs(expires_at) WHERE state IN ('QUEUED','RUNNING');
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
