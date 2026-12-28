CREATE TABLE "identity_members" (
  "id" varchar(36) PRIMARY KEY,
  "status" varchar(32) NOT NULL,
  "created_at" timestamp NOT NULL
);
CREATE TABLE "catalog_regions" (
  "id" varchar(36) PRIMARY KEY,
  "parent_id" varchar(36),
  "code" varchar UNIQUE NOT NULL,
  "name" varchar NOT NULL,
  "level" varchar(32) NOT NULL,
  "active" boolean NOT NULL
);
CREATE TABLE "catalog_region_source_codes" (
  "provider" varchar NOT NULL,
  "dataset" varchar NOT NULL,
  "source_code" varchar NOT NULL,
  "valid_from" date NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "valid_to" date,
  PRIMARY KEY ("provider", "dataset", "source_code", "valid_from")
);
CREATE TABLE "catalog_dataset_revisions" (
  "id" varchar(36) PRIMARY KEY,
  "dataset" varchar NOT NULL,
  "status" varchar(32) NOT NULL,
  "base_revision_id" varchar(36),
  "source_observed_at" timestamp,
  "fetched_at" timestamp NOT NULL,
  "published_at" timestamp
);
CREATE TABLE "catalog_active_datasets" (
  "dataset" varchar PRIMARY KEY,
  "revision_id" varchar(36) NOT NULL,
  "activated_at" timestamp NOT NULL
);
CREATE TABLE "catalog_place_identity" (
  "id" varchar(36) PRIMARY KEY,
  "created_at" timestamp NOT NULL
);
CREATE TABLE "catalog_place_public_ids" (
  "public_id" varchar PRIMARY KEY,
  "place_id" varchar(36) UNIQUE NOT NULL,
  "created_at" timestamp NOT NULL
);
CREATE TABLE "catalog_place_sources" (
  "id" varchar(36) PRIMARY KEY,
  "place_id" varchar(36) NOT NULL,
  "provider" varchar NOT NULL,
  "dataset" varchar NOT NULL,
  "external_id" varchar NOT NULL,
  "language" varchar NOT NULL,
  "fetched_at" timestamp NOT NULL,
  "payload_hash" varchar
);
CREATE TABLE "catalog_place_versions" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "source_ref_id" varchar(36) NOT NULL,
  "region_id" varchar(36),
  "name" varchar NOT NULL,
  "category" varchar NOT NULL,
  "address" text,
  "location" text,
  "overview" text,
  "visit_review_eligible" boolean NOT NULL,
  "status" varchar(32) NOT NULL,
  "normalized_hash" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "place_id")
);
CREATE TABLE "map_rooms" (
  "id" varchar(36) NOT NULL,
  "created_by" varchar(36) NOT NULL,
  "status" text NOT NULL,
  "created_at" timestamp NOT NULL,
  "expires_at" timestamp,
  "closed_at" timestamp,
  "closed_by" varchar(36),
  "last_event_seq" bigint NOT NULL,
  "room_kind" text NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "map_room_invites" (
  "id" varchar(36) NOT NULL,
  "room_id" varchar(36) NOT NULL,
  "token_hash" varchar(64) NOT NULL,
  "created_by" varchar(36) NOT NULL,
  "created_at" timestamp NOT NULL,
  "expires_at" timestamp NOT NULL,
  "revoked_at" timestamp,
  PRIMARY KEY ("id")
);
CREATE TABLE "map_room_members" (
  "room_id" varchar(36) NOT NULL,
  "member_id" varchar(36) NOT NULL,
  "role" text NOT NULL,
  "joined_at" timestamp NOT NULL,
  PRIMARY KEY ("room_id", "member_id")
);
CREATE TABLE "map_room_sessions" (
  "id" varchar(36) NOT NULL,
  "room_id" varchar(36) NOT NULL,
  "member_id" varchar(36) NOT NULL,
  "instance_id" varchar(64) NOT NULL,
  "connected_at" timestamp NOT NULL,
  "disconnected_at" timestamp,
  "end_reason" varchar(32),
  PRIMARY KEY ("id")
);
CREATE TABLE "map_room_events" (
  "room_id" varchar(36) NOT NULL,
  "seq" bigint NOT NULL,
  "event_type" text NOT NULL,
  "actor_member_id" varchar(36),
  "session_id" varchar(36),
  "client_op_id" varchar(36),
  "pin_id" varchar(36),
  "payload" text NOT NULL,
  "created_at" timestamp NOT NULL,
  PRIMARY KEY ("room_id", "seq")
);
CREATE TABLE "map_room_pins" (
  "room_id" varchar(36) NOT NULL,
  "pin_id" varchar(36) NOT NULL,
  "place_public_id" varchar NOT NULL,
  "place_name" varchar(80) NOT NULL,
  "lat" numeric(9,6) NOT NULL,
  "lng" numeric(9,6) NOT NULL,
  "added_by" varchar(36) NOT NULL,
  "added_at" timestamp NOT NULL,
  "added_seq" bigint NOT NULL,
  "removed_by" varchar(36),
  "removed_at" timestamp,
  "removed_seq" bigint,
  PRIMARY KEY ("room_id", "pin_id")
);
CREATE TABLE "trip_plans" (
  "id" varchar(36) NOT NULL,
  "room_id" varchar(36) NOT NULL,
  "room_kind" text,
  "title" text NOT NULL,
  "start_date" date NOT NULL,
  "end_date" date NOT NULL,
  "time_zone" text NOT NULL,
  "palette" text[] NOT NULL,
  "revision" bigint NOT NULL,
  "meta_version" bigint NOT NULL,
  "created_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "trip_days" (
  "id" varchar(36) NOT NULL,
  "plan_id" varchar(36) NOT NULL,
  "service_date" date NOT NULL,
  "day_version" bigint NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "trip_custom_places" (
  "id" varchar(36) NOT NULL,
  "plan_id" varchar(36) NOT NULL,
  "name" varchar(80) NOT NULL,
  "kind" text NOT NULL,
  "lat" numeric(9,6),
  "lng" numeric(9,6),
  PRIMARY KEY ("id")
);
CREATE TABLE "trip_stops" (
  "id" varchar(36) NOT NULL,
  "plan_id" varchar(36) NOT NULL,
  "day_id" varchar(36) NOT NULL,
  "position" integer NOT NULL,
  "place_public_id" varchar,
  "custom_place_id" varchar(36),
  "catalog_revision_id" varchar(36),
  "catalog_provider" text,
  "catalog_category" text,
  "catalog_data_as_of" date,
  "catalog_name" text,
  "catalog_lat" numeric(9,6),
  "catalog_lng" numeric(9,6),
  "stay_min" integer NOT NULL,
  "fixed_start_min" integer,
  "cost_krw" bigint,
  "stop_version" bigint NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "trip_legs" (
  "day_id" varchar(36) NOT NULL,
  "from_stop_id" varchar(36) NOT NULL,
  "to_stop_id" varchar(36) NOT NULL,
  "mode" text NOT NULL,
  "travel_min" integer,
  PRIMARY KEY ("from_stop_id")
);
CREATE TABLE "trip_memos" (
  "stop_id" varchar(36) NOT NULL,
  "body" varchar(240),
  "memo_version" bigint NOT NULL,
  PRIMARY KEY ("stop_id")
);
CREATE TABLE "trip_leases" (
  "stop_id" varchar(36) NOT NULL,
  "holder_id" varchar(36) NOT NULL,
  "session_id" varchar(36) NOT NULL,
  "lease_id" varchar(36) NOT NULL,
  "expires_at" timestamp NOT NULL,
  PRIMARY KEY ("stop_id")
);
CREATE TABLE "trip_events" (
  "plan_id" varchar(36) NOT NULL,
  "revision" bigint NOT NULL,
  "op_id" varchar(36) NOT NULL,
  "actor_id" varchar(36),
  "kind" text NOT NULL,
  "request_fingerprint" bytea NOT NULL,
  "receipt" text NOT NULL,
  "changed_day_ids" varchar(36)[] NOT NULL,
  "meta_changed" boolean NOT NULL,
  "created_at" timestamp NOT NULL,
  "published_at" timestamp,
  "attempts" integer NOT NULL,
  "next_attempt_at" timestamp NOT NULL,
  PRIMARY KEY ("plan_id", "revision")
);
CREATE TABLE "trip_exports" (
  "id" varchar(36) NOT NULL,
  "owner_id" varchar(36) NOT NULL,
  "source_plan_id" varchar(36) NOT NULL,
  "current_version" bigint NOT NULL,
  "updated_at" timestamp NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "trip_export_versions" (
  "export_id" varchar(36) NOT NULL,
  "version" bigint NOT NULL,
  "source_revision" bigint NOT NULL,
  "schema_version" integer NOT NULL,
  "snapshot" text NOT NULL,
  "created_at" timestamp NOT NULL,
  PRIMARY KEY ("export_id", "version")
);
CREATE TABLE "trip_export_receipts" (
  "owner_id" varchar(36) NOT NULL,
  "op_id" varchar(36) NOT NULL,
  "request_fingerprint" bytea NOT NULL,
  "export_id" varchar(36) NOT NULL,
  "version" bigint NOT NULL,
  PRIMARY KEY ("owner_id", "op_id")
);
CREATE TABLE "diary_months" (
  "owner_id" varchar(36) NOT NULL,
  "month_kst" date NOT NULL,
  "reserved" integer NOT NULL,
  "used" integer NOT NULL,
  PRIMARY KEY ("owner_id", "month_kst")
);
CREATE TABLE "diary_jobs" (
  "id" varchar(36) NOT NULL,
  "owner_id" varchar(36) NOT NULL,
  "month_kst" date NOT NULL,
  "op_id" varchar(36) NOT NULL,
  "request_fingerprint" bytea NOT NULL,
  "export_id" varchar(36) NOT NULL,
  "version" bigint NOT NULL,
  "state" text NOT NULL,
  "generation" integer NOT NULL,
  "expires_at" timestamp NOT NULL,
  "result" text,
  "created_at" timestamp NOT NULL,
  PRIMARY KEY ("id")
);
CREATE TABLE "planner_place_search" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "category" varchar NOT NULL,
  "normalized_name" text NOT NULL,
  "branch_name" text,
  "industry_code" varchar,
  PRIMARY KEY ("revision_id", "place_id")
);
CREATE TABLE "planner_region_coverage" (
  "revision_id" varchar(36) NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "category" varchar NOT NULL,
  "data_as_of" date NOT NULL,
  PRIMARY KEY ("revision_id", "region_id", "category")
);
ALTER TABLE "catalog_place_public_ids" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");
ALTER TABLE "map_rooms" ADD FOREIGN KEY ("created_by") REFERENCES "identity_members" ("id");
ALTER TABLE "map_rooms" ADD FOREIGN KEY ("closed_by") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_invites" ADD FOREIGN KEY ("room_id") REFERENCES "map_rooms" ("id");
ALTER TABLE "map_room_invites" ADD FOREIGN KEY ("created_by") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_members" ADD FOREIGN KEY ("room_id") REFERENCES "map_rooms" ("id");
ALTER TABLE "map_room_members" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_sessions" ADD FOREIGN KEY ("room_id") REFERENCES "map_rooms" ("id");
ALTER TABLE "map_room_sessions" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_events" ADD FOREIGN KEY ("room_id") REFERENCES "map_rooms" ("id");
ALTER TABLE "map_room_events" ADD FOREIGN KEY ("actor_member_id") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_events" ADD FOREIGN KEY ("session_id") REFERENCES "map_room_sessions" ("id");
ALTER TABLE "map_room_pins" ADD FOREIGN KEY ("room_id") REFERENCES "map_rooms" ("id");
ALTER TABLE "map_room_pins" ADD FOREIGN KEY ("place_public_id") REFERENCES "catalog_place_public_ids" ("public_id");
ALTER TABLE "map_room_pins" ADD FOREIGN KEY ("added_by") REFERENCES "identity_members" ("id");
ALTER TABLE "map_room_pins" ADD FOREIGN KEY ("removed_by") REFERENCES "identity_members" ("id");
ALTER TABLE "trip_plans" ADD FOREIGN KEY ("room_id", "room_kind") REFERENCES "map_rooms" ("id", "room_kind");
ALTER TABLE "trip_days" ADD FOREIGN KEY ("plan_id") REFERENCES "trip_plans" ("id");
ALTER TABLE "trip_custom_places" ADD FOREIGN KEY ("plan_id") REFERENCES "trip_plans" ("id");
ALTER TABLE "trip_stops" ADD FOREIGN KEY ("place_public_id") REFERENCES "catalog_place_public_ids" ("public_id");
ALTER TABLE "trip_stops" ADD FOREIGN KEY ("plan_id", "custom_place_id") REFERENCES "trip_custom_places" ("plan_id", "id");
ALTER TABLE "trip_stops" ADD FOREIGN KEY ("plan_id", "day_id") REFERENCES "trip_days" ("plan_id", "id");
ALTER TABLE "trip_legs" ADD FOREIGN KEY ("day_id", "from_stop_id") REFERENCES "trip_stops" ("day_id", "id");
ALTER TABLE "trip_legs" ADD FOREIGN KEY ("day_id", "to_stop_id") REFERENCES "trip_stops" ("day_id", "id");
ALTER TABLE "trip_memos" ADD FOREIGN KEY ("stop_id") REFERENCES "trip_stops" ("id");
ALTER TABLE "trip_leases" ADD FOREIGN KEY ("holder_id") REFERENCES "identity_members" ("id");
ALTER TABLE "trip_leases" ADD FOREIGN KEY ("session_id") REFERENCES "map_room_sessions" ("id");
ALTER TABLE "trip_leases" ADD FOREIGN KEY ("stop_id") REFERENCES "trip_stops" ("id");
ALTER TABLE "trip_events" ADD FOREIGN KEY ("actor_id") REFERENCES "identity_members" ("id");
ALTER TABLE "trip_events" ADD FOREIGN KEY ("plan_id") REFERENCES "trip_plans" ("id");
ALTER TABLE "trip_exports" ADD FOREIGN KEY ("id", "current_version") REFERENCES "trip_export_versions" ("export_id", "version");
ALTER TABLE "trip_exports" ADD FOREIGN KEY ("owner_id") REFERENCES "identity_members" ("id");
ALTER TABLE "trip_export_versions" ADD FOREIGN KEY ("export_id") REFERENCES "trip_exports" ("id");
ALTER TABLE "trip_export_receipts" ADD FOREIGN KEY ("export_id", "version") REFERENCES "trip_export_versions" ("export_id", "version");
ALTER TABLE "trip_export_receipts" ADD FOREIGN KEY ("owner_id", "export_id") REFERENCES "trip_exports" ("owner_id", "id");
ALTER TABLE "diary_months" ADD FOREIGN KEY ("owner_id") REFERENCES "identity_members" ("id");
ALTER TABLE "diary_jobs" ADD FOREIGN KEY ("export_id", "version") REFERENCES "trip_export_versions" ("export_id", "version");
ALTER TABLE "diary_jobs" ADD FOREIGN KEY ("owner_id", "export_id") REFERENCES "trip_exports" ("owner_id", "id");
ALTER TABLE "diary_jobs" ADD FOREIGN KEY ("owner_id", "month_kst") REFERENCES "diary_months" ("owner_id", "month_kst");
ALTER TABLE "planner_place_search" ADD FOREIGN KEY ("revision_id", "place_id") REFERENCES "catalog_place_versions" ("revision_id", "place_id");
ALTER TABLE "planner_place_search" ADD FOREIGN KEY ("revision_id", "region_id", "category") REFERENCES "planner_region_coverage" ("revision_id", "region_id", "category");
ALTER TABLE "planner_region_coverage" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");
ALTER TABLE "planner_region_coverage" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");
ALTER TABLE "catalog_regions" ADD FOREIGN KEY ("parent_id") REFERENCES "catalog_regions" ("id");
ALTER TABLE "catalog_region_source_codes" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");
ALTER TABLE "catalog_dataset_revisions" ADD FOREIGN KEY ("base_revision_id") REFERENCES "catalog_dataset_revisions" ("id");
ALTER TABLE "catalog_active_datasets" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");
ALTER TABLE "catalog_place_sources" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");
ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");
ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");
ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");
ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");
