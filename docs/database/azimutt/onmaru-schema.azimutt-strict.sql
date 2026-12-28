CREATE TABLE "identity_members" (
  "id" varchar(36) PRIMARY KEY,
  "status" varchar(32) NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "identity_external_accounts" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "provider" varchar NOT NULL,
  "issuer" varchar NOT NULL,
  "subject" varchar NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "identity_sessions" (
  "token_hash" varchar PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "created_at" timestamp NOT NULL,
  "last_seen_at" timestamp NOT NULL,
  "absolute_expires_at" timestamp NOT NULL,
  "revoked_at" timestamp
);

CREATE TABLE "identity_guests" (
  "id" varchar(36) PRIMARY KEY,
  "token_hash" varchar UNIQUE NOT NULL,
  "expires_at" timestamp NOT NULL,
  "revoked_at" timestamp
);

CREATE TABLE "identity_oauth_states" (
  "state_hash" varchar PRIMARY KEY,
  "guest_id" varchar(36),
  "browser_nonce_hash" varchar NOT NULL,
  "pkce_verifier_hash" varchar NOT NULL,
  "exploration_id" varchar(36),
  "provider" varchar NOT NULL,
  "return_path" varchar NOT NULL,
  "expires_at" timestamp NOT NULL,
  "consumed_at" timestamp
);

CREATE TABLE "identity_exploration_grants" (
  "member_id" varchar(36) NOT NULL,
  "exploration_id" varchar(36) NOT NULL,
  "expires_at" timestamp NOT NULL,
  PRIMARY KEY ("member_id", "exploration_id")
);

CREATE TABLE "identity_admin_accounts" (
  "id" varchar(36) PRIMARY KEY,
  "email" varchar NOT NULL,
  "password_hash" varchar NOT NULL,
  "nickname" varchar NOT NULL,
  "role" varchar NOT NULL,
  "status" varchar NOT NULL,
  "last_login_at" timestamp,
  "tokens_valid_after" timestamp NOT NULL,
  "created_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL
);

CREATE TABLE "identity_admin_access_token_revocations" (
  "jti_hash" varchar PRIMARY KEY,
  "admin_id" varchar(36) NOT NULL,
  "expires_at" timestamp NOT NULL,
  "revoked_at" timestamp NOT NULL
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

CREATE TABLE "catalog_region_boundaries" (
  "boundary_revision" varchar NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "geometry" text NOT NULL,
  "source_name" varchar NOT NULL,
  "rights_note" text NOT NULL,
  "observed_at" timestamp NOT NULL,
  PRIMARY KEY ("boundary_revision", "region_id")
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

CREATE TABLE "catalog_external_places" (
  "provider" varchar NOT NULL,
  "external_id" varchar(128) NOT NULL,
  "place_id" varchar(36) UNIQUE NOT NULL,
  "public_place_id" varchar UNIQUE NOT NULL,
  "name" varchar(100) NOT NULL,
  "region_code" varchar NOT NULL,
  "location" text NOT NULL,
  "provenance" varchar NOT NULL,
  "created_at" timestamp NOT NULL,
  PRIMARY KEY ("provider", "external_id")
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

CREATE TABLE "map_place_read_projection" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "public_id" varchar NOT NULL,
  "name" varchar NOT NULL,
  "normalized_name" varchar NOT NULL,
  "status" varchar(32) NOT NULL,
  "location_geom" text NOT NULL,
  "sido_code" varchar,
  "sigungu_code" varchar,
  "eupmyeondong_code" varchar,
  "display_category" varchar NOT NULL,
  "thumbnail_url" text,
  "summary" text,
  "sort_key" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "place_id")
);

CREATE TABLE "map_place_category_projection" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "canonical_category" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "place_id", "canonical_category")
);

CREATE TABLE "map_scope_count_projection" (
  "revision_id" varchar(36) NOT NULL,
  "scope_type" varchar NOT NULL,
  "region_code" varchar NOT NULL,
  "canonical_category" varchar NOT NULL,
  "place_count" int NOT NULL,
  PRIMARY KEY ("revision_id", "scope_type", "region_code", "canonical_category")
);

CREATE TABLE "map_projection_publications" (
  "revision_id" varchar(36) NOT NULL,
  "projection_name" varchar NOT NULL,
  "mapping_version" varchar NOT NULL,
  "row_count" int NOT NULL,
  "checksum" varchar NOT NULL,
  "published_at" timestamp NOT NULL,
  "status" varchar(32) NOT NULL,
  PRIMARY KEY ("revision_id", "projection_name")
);

CREATE TABLE "catalog_kto_korean_content_versions" (
  "revision_id" varchar(36) NOT NULL,
  "source_ref_id" varchar(36) NOT NULL,
  "contentid" varchar NOT NULL,
  "contenttypeid" varchar,
  "title" varchar NOT NULL,
  "addr1" text,
  "addr2" text,
  "zipcode" varchar,
  "areacode" varchar,
  "sigungucode" varchar,
  "cat1" varchar,
  "cat2" varchar,
  "cat3" varchar,
  "lcls_systm1" varchar,
  "lcls_systm2" varchar,
  "lcls_systm3" varchar,
  "firstimage" text,
  "firstimage2" text,
  "cpyrht_div_cd" varchar,
  "mapx" numeric,
  "mapy" numeric,
  "mlevel" varchar,
  "tel" varchar,
  "createdtime" varchar,
  "modifiedtime" varchar,
  "showflag" varchar,
  "raw_hash" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "source_ref_id")
);

CREATE TABLE "catalog_kto_korean_intro_versions" (
  "revision_id" varchar(36) NOT NULL,
  "source_ref_id" varchar(36) NOT NULL,
  "heritage1" varchar,
  "heritage2" varchar,
  "heritage3" varchar,
  "infocenter" text,
  "opendate" text,
  "restdate" text,
  "expguide" text,
  "expagerange" text,
  "accomcount" text,
  "useseason" text,
  "usetime" text,
  "parking" text,
  "chkbabycarriage" text,
  "chkpet" text,
  "chkcreditcard" text,
  "raw_hash" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "source_ref_id")
);

CREATE TABLE "catalog_kto_korean_info_versions" (
  "revision_id" varchar(36) NOT NULL,
  "source_ref_id" varchar(36) NOT NULL,
  "serialnum" varchar NOT NULL,
  "infoname" varchar,
  "infotext" text,
  "fldgubun" varchar,
  "raw_hash" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "source_ref_id", "serialnum")
);

CREATE TABLE "catalog_place_image_versions" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "position" int NOT NULL,
  "origin_img_url" text NOT NULL,
  "small_image_url" text,
  "image_name" varchar,
  "source_ref_id" varchar(36) NOT NULL,
  "rights_note" text,
  PRIMARY KEY ("revision_id", "place_id", "position")
);

CREATE TABLE "catalog_hanok_detail_versions" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "type" varchar,
  "hours" text,
  "parking" text,
  "homepage" text,
  "source_ref_id" varchar(36) NOT NULL,
  PRIMARY KEY ("revision_id", "place_id")
);

CREATE TABLE "catalog_place_content_tag_versions" (
  "revision_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "position" int NOT NULL,
  "label" varchar NOT NULL,
  "score" numeric NOT NULL,
  "source" varchar(32) NOT NULL,
  "algorithm_version" varchar NOT NULL,
  "source_hash" varchar NOT NULL,
  "generated_at" timestamp NOT NULL,
  PRIMARY KEY ("revision_id", "place_id", "position")
);

CREATE TABLE "content_tag_overrides" (
  "id" varchar(36) PRIMARY KEY,
  "target_type" varchar(32) NOT NULL,
  "target_id" varchar(36) NOT NULL,
  "label" varchar NOT NULL,
  "action" varchar(32) NOT NULL,
  "reason" text,
  "created_by" varchar(36),
  "created_at" timestamp NOT NULL,
  "expires_at" timestamp
);

CREATE TABLE "selected_discovery_runs" (
  "id" varchar(36) PRIMARY KEY,
  "due_at" timestamp UNIQUE NOT NULL,
  "status" varchar NOT NULL,
  "detail_requests" int NOT NULL DEFAULT 0,
  "failure_code" varchar,
  "started_at" timestamp NOT NULL,
  "finished_at" timestamp
);

CREATE TABLE "selected_discovery_checkpoints" (
  "run_id" varchar(36) NOT NULL,
  "operation" varchar NOT NULL,
  "filter_value" varchar NOT NULL,
  "page_number" int NOT NULL,
  "received" int NOT NULL,
  "expected" int NOT NULL,
  "candidate_count" int NOT NULL,
  "quarantine_count" int NOT NULL,
  PRIMARY KEY ("run_id", "operation", "filter_value", "page_number")
);

CREATE TABLE "selected_discovery_revisions" (
  "id" varchar(36) PRIMARY KEY,
  "base_revision_id" varchar(36),
  "status" varchar NOT NULL,
  "policy_version" varchar NOT NULL,
  "hash_schema_version" varchar NOT NULL,
  "added_count" int NOT NULL,
  "changed_count" int NOT NULL,
  "unchanged_count" int NOT NULL,
  "missing_count" int NOT NULL,
  "quarantine_count" int NOT NULL,
  "approved_count" int NOT NULL,
  "detail_requests" int NOT NULL,
  "counts_by_region" text NOT NULL,
  "counts_by_role" text NOT NULL,
  "created_at" timestamp NOT NULL,
  "published_at" timestamp
);

CREATE TABLE "selected_discovery_candidates" (
  "revision_id" varchar(36) NOT NULL,
  "content_id" varchar NOT NULL,
  "raw" text NOT NULL,
  "list_hash" char(64) NOT NULL,
  "detail_hash" char(64) NOT NULL,
  "hash_schema_version" varchar NOT NULL,
  "policy_version" varchar NOT NULL,
  "decision" varchar NOT NULL,
  "role" varchar,
  "reason_code" varchar NOT NULL,
  "diff_status" varchar NOT NULL,
  "modifiedtime" varchar,
  PRIMARY KEY ("revision_id", "content_id")
);

CREATE TABLE "selected_discovery_quarantines" (
  "id" varchar(36) PRIMARY KEY,
  "revision_id" varchar(36) NOT NULL,
  "content_id" varchar,
  "reason_code" varchar NOT NULL,
  "decision" varchar NOT NULL,
  "policy_reason" varchar NOT NULL,
  "raw" text NOT NULL
);

CREATE TABLE "selected_discovery_approvals" (
  "content_id" varchar PRIMARY KEY,
  "list_hash" char(64) NOT NULL,
  "detail_hash" char(64) NOT NULL,
  "role" varchar NOT NULL,
  "source_fingerprint" text NOT NULL,
  "detail_reviewed" boolean NOT NULL,
  "rights_reviewed" boolean NOT NULL,
  "evidence_ref" text NOT NULL,
  "approved_by" varchar NOT NULL,
  "approved_at" timestamp NOT NULL
);

CREATE TABLE "selected_discovery_approval_audit" (
  "id" varchar(36) PRIMARY KEY,
  "content_id" varchar NOT NULL,
  "action" varchar NOT NULL,
  "actor" varchar NOT NULL,
  "list_hash" char(64),
  "detail_hash" char(64),
  "evidence_ref" text,
  "recorded_at" timestamp NOT NULL
);

CREATE TABLE "selected_discovery_public_items" (
  "revision_id" varchar(36) NOT NULL,
  "content_id" varchar NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "role" varchar NOT NULL,
  "region_code" varchar,
  "raw" text NOT NULL,
  PRIMARY KEY ("revision_id", "content_id")
);

CREATE TABLE "selected_discovery_active" (
  "singleton" boolean PRIMARY KEY,
  "revision_id" varchar(36) NOT NULL,
  "activated_at" timestamp NOT NULL
);

CREATE TABLE "k_contents" (
  "id" varchar(36) PRIMARY KEY,
  "title" varchar NOT NULL,
  "normalized_title" varchar NOT NULL,
  "work_type" varchar NOT NULL,
  "release_year" smallint,
  "season_key" varchar,
  "status" varchar NOT NULL,
  "verified_by" varchar,
  "verified_at" timestamp,
  "rule_version" varchar,
  "model_version" varchar,
  "created_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL
);

CREATE TABLE "k_content_aliases" (
  "id" varchar(36) PRIMARY KEY,
  "k_content_id" varchar(36) NOT NULL,
  "alias_text" varchar NOT NULL,
  "normalized_alias" varchar NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "k_content_metadata_sources" (
  "id" varchar(36) PRIMARY KEY,
  "k_content_id" varchar(36) NOT NULL,
  "canonical_url" text NOT NULL,
  "source_type" varchar NOT NULL,
  "title" text NOT NULL,
  "publisher" varchar,
  "excerpt" text,
  "document_location" text,
  "published_at" timestamp,
  "observed_at" timestamp NOT NULL,
  "status" varchar NOT NULL,
  "verified_by" varchar,
  "verified_at" timestamp,
  "rule_version" varchar,
  "model_version" varchar
);

CREATE TABLE "k_content_units" (
  "id" varchar(36) PRIMARY KEY,
  "k_content_id" varchar(36) NOT NULL,
  "unit_type" varchar NOT NULL,
  "unit_key" varchar NOT NULL,
  "title" varchar
);

CREATE TABLE "k_content_creative_parties" (
  "id" varchar(36) PRIMARY KEY,
  "name" varchar NOT NULL,
  "normalized_name" varchar NOT NULL,
  "party_type" varchar NOT NULL,
  "status" varchar NOT NULL
);

CREATE TABLE "k_content_party_aliases" (
  "id" varchar(36) PRIMARY KEY,
  "party_id" varchar(36) NOT NULL,
  "alias_text" varchar NOT NULL,
  "normalized_alias" varchar NOT NULL
);

CREATE TABLE "k_content_credits" (
  "id" varchar(36) PRIMARY KEY,
  "k_content_id" varchar(36) NOT NULL,
  "party_id" varchar(36) NOT NULL,
  "source_id" varchar(36) NOT NULL,
  "role" varchar NOT NULL
);

CREATE TABLE "k_content_place_relations" (
  "id" varchar(36) PRIMARY KEY,
  "place_id" varchar(36) NOT NULL,
  "k_content_id" varchar(36) NOT NULL,
  "relation_type" varchar NOT NULL,
  "status" varchar NOT NULL,
  "confidence" decimal,
  "verified_by" varchar,
  "verified_at" timestamp,
  "rule_version" varchar,
  "model_version" varchar,
  "review_reason" varchar
);

CREATE TABLE "k_content_relation_evidence" (
  "id" varchar(36) PRIMARY KEY,
  "relation_id" varchar(36) NOT NULL,
  "canonical_url" text NOT NULL,
  "source_type" varchar NOT NULL,
  "title" text NOT NULL,
  "publisher" varchar,
  "filming_excerpt" text NOT NULL,
  "document_location" text,
  "published_at" timestamp,
  "observed_at" timestamp NOT NULL,
  "status" varchar NOT NULL,
  "verified_by" varchar,
  "verified_at" timestamp,
  "rule_version" varchar,
  "model_version" varchar
);

CREATE TABLE "k_content_appearance_contexts" (
  "id" varchar(36) PRIMARY KEY,
  "relation_id" varchar(36) NOT NULL,
  "k_content_id" varchar(36) NOT NULL,
  "unit_id" varchar(36),
  "evidence_id" varchar(36) NOT NULL,
  "scene_description" text,
  "document_location" text
);

CREATE TABLE "k_content_tags" (
  "id" varchar(36) PRIMARY KEY,
  "code" varchar UNIQUE NOT NULL,
  "scope" varchar NOT NULL,
  "group_code" varchar NOT NULL,
  "label_ko" varchar NOT NULL,
  "label_en" varchar,
  "active" boolean NOT NULL,
  "policy_version" varchar NOT NULL
);

CREATE TABLE "k_content_tag_aliases" (
  "id" varchar(36) PRIMARY KEY,
  "tag_id" varchar(36) NOT NULL,
  "scope" varchar NOT NULL,
  "group_code" varchar NOT NULL,
  "alias_text" varchar NOT NULL,
  "normalized_alias" varchar NOT NULL
);

CREATE TABLE "k_content_work_tags" (
  "k_content_id" varchar(36) NOT NULL,
  "tag_id" varchar(36) NOT NULL,
  "source_id" varchar(36) NOT NULL,
  "status" varchar NOT NULL,
  PRIMARY KEY ("k_content_id", "tag_id")
);

CREATE TABLE "k_content_relation_tags" (
  "relation_id" varchar(36) NOT NULL,
  "tag_id" varchar(36) NOT NULL,
  "evidence_id" varchar(36) NOT NULL,
  "status" varchar NOT NULL,
  PRIMARY KEY ("relation_id", "tag_id")
);

CREATE TABLE "k_content_tag_candidates" (
  "id" varchar(36) PRIMARY KEY,
  "scope" varchar NOT NULL,
  "k_content_id" varchar(36),
  "relation_id" varchar(36),
  "source_id" varchar(36),
  "evidence_id" varchar(36),
  "raw_label" varchar NOT NULL,
  "normalized_label" varchar NOT NULL,
  "group_hint" varchar NOT NULL,
  "supporting_quote" text NOT NULL,
  "extraction_run_id" varchar(36),
  "model_version" varchar,
  "status" varchar NOT NULL,
  "resolved_tag_id" varchar(36)
);

CREATE TABLE "k_content_work_summary_points" (
  "id" varchar(36) PRIMARY KEY,
  "k_content_id" varchar(36) NOT NULL,
  "position" smallint NOT NULL,
  "summary_text" varchar NOT NULL,
  "source_id" varchar(36) NOT NULL,
  "status" varchar NOT NULL,
  "generated_at" timestamp,
  "prompt_version" varchar,
  "source_fingerprint" varchar,
  "edited_by" varchar
);

CREATE TABLE "k_content_relation_summary_points" (
  "id" varchar(36) PRIMARY KEY,
  "relation_id" varchar(36) NOT NULL,
  "position" smallint NOT NULL,
  "summary_text" varchar NOT NULL,
  "evidence_id" varchar(36) NOT NULL,
  "status" varchar NOT NULL,
  "generated_at" timestamp,
  "prompt_version" varchar,
  "source_fingerprint" varchar,
  "edited_by" varchar
);

CREATE TABLE "k_content_research_jobs" (
  "id" varchar(36) PRIMARY KEY,
  "place_id" varchar(36) NOT NULL,
  "reason" varchar NOT NULL,
  "source_fingerprint" varchar NOT NULL,
  "input_json" text NOT NULL,
  "status" varchar NOT NULL,
  "attempts" integer NOT NULL,
  "requeue_epoch" integer NOT NULL,
  "max_attempts" integer NOT NULL,
  "available_at" timestamp NOT NULL,
  "lease_owner" varchar,
  "lease_token_hash" varchar,
  "lease_expires_at" timestamp,
  "result_status" varchar,
  "result_json" text,
  "schema_version" varchar,
  "prompt_version" varchar,
  "model_version" varchar,
  "completed_at" timestamp,
  "last_failure_code" varchar,
  "created_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL
);

CREATE TABLE "k_content_research_runs" (
  "id" varchar(36) PRIMARY KEY,
  "job_id" varchar(36) NOT NULL,
  "requeue_epoch" integer NOT NULL,
  "attempt" integer NOT NULL,
  "worker_id" varchar NOT NULL,
  "started_at" timestamp NOT NULL,
  "finished_at" timestamp,
  "outcome" varchar,
  "failure_code" varchar
);

CREATE TABLE "k_content_research_evidence" (
  "id" varchar(36) PRIMARY KEY,
  "job_id" varchar(36) NOT NULL,
  "canonical_url" text NOT NULL,
  "title" text NOT NULL,
  "publisher" varchar,
  "excerpt" varchar NOT NULL,
  "observed_at" timestamp NOT NULL,
  "source_verified_at" timestamp,
  "source_verified_by" varchar
);

CREATE TABLE "k_content_research_receipts" (
  "id" varchar(36) PRIMARY KEY,
  "job_id" varchar(36) NOT NULL,
  "idempotency_key" varchar NOT NULL,
  "request_hash" varchar NOT NULL,
  "outcome" varchar NOT NULL,
  "worker_id" varchar NOT NULL,
  "lease_token_hash" varchar NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "k_content_research_events" (
  "id" varchar(36) PRIMARY KEY,
  "job_id" varchar(36) NOT NULL,
  "event_type" varchar NOT NULL,
  "actor" varchar NOT NULL,
  "detail_code" varchar,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "k_content_validation_runs" (
  "id" varchar(36) PRIMARY KEY,
  "job_id" varchar(36) NOT NULL,
  "requeue_epoch" integer NOT NULL,
  "input_fingerprint" varchar NOT NULL,
  "source_fingerprint" varchar NOT NULL,
  "schema_version" varchar NOT NULL,
  "prompt_version" varchar NOT NULL,
  "model_version" varchar NOT NULL,
  "rule_version" varchar NOT NULL,
  "status" varchar NOT NULL,
  "candidate_count" integer NOT NULL,
  "validated_at" timestamp NOT NULL
);

CREATE TABLE "k_content_validation_reviews" (
  "id" varchar(36) PRIMARY KEY,
  "validation_run_id" varchar(36) NOT NULL,
  "candidate_index" integer NOT NULL,
  "relation_id" varchar(36),
  "reason_code" varchar NOT NULL,
  "candidate_json" text NOT NULL,
  "state" varchar NOT NULL,
  "reviewed_by" varchar,
  "reviewed_at" timestamp,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "k_content_validation_audit" (
  "id" varchar(36) PRIMARY KEY,
  "validation_run_id" varchar(36) NOT NULL,
  "review_id" varchar(36),
  "action" varchar NOT NULL,
  "actor" varchar NOT NULL,
  "detail_code" varchar,
  "recorded_at" timestamp NOT NULL
);

CREATE TABLE "audio_odii_spots" (
  "id" varchar(36) PRIMARY KEY,
  "provider" varchar NOT NULL,
  "tid" varchar NOT NULL,
  "tlid" varchar NOT NULL,
  "lang_code" varchar NOT NULL,
  "created_at" timestamp NOT NULL,
  "public_id" varchar(36) NOT NULL
);

CREATE TABLE "audio_odii_stories" (
  "id" varchar(36) PRIMARY KEY,
  "spot_id" varchar(36) NOT NULL,
  "provider" varchar NOT NULL,
  "stid" varchar NOT NULL,
  "stlid" varchar NOT NULL,
  "lang_code" varchar NOT NULL,
  "created_at" timestamp NOT NULL,
  "public_id" varchar(36) NOT NULL
);

CREATE TABLE "audio_spot_versions" (
  "revision_id" varchar(36) NOT NULL,
  "spot_id" varchar(36) NOT NULL,
  "title" varchar NOT NULL,
  "address" text,
  "location" text,
  "status" varchar(32) NOT NULL,
  "hash" varchar NOT NULL,
  "source_modified_at" timestamp,
  "observed" boolean NOT NULL DEFAULT true,
  "missing_observations" int NOT NULL DEFAULT 0,
  PRIMARY KEY ("revision_id", "spot_id")
);

CREATE TABLE "audio_story_versions" (
  "revision_id" varchar(36) NOT NULL,
  "story_id" varchar(36) NOT NULL,
  "spot_id" varchar(36) NOT NULL,
  "title" varchar NOT NULL,
  "script" text,
  "audio_url" text,
  "image_url" text,
  "duration_seconds" int,
  "status" varchar(32) NOT NULL,
  "hash" varchar NOT NULL,
  "transcript_provenance" varchar NOT NULL,
  "source_modified_at" timestamp,
  "observed" boolean NOT NULL DEFAULT true,
  "missing_observations" int NOT NULL DEFAULT 0,
  PRIMARY KEY ("revision_id", "story_id")
);

CREATE TABLE "audio_revision_stages" (
  "revision_id" varchar(36) PRIMARY KEY,
  "ready" boolean NOT NULL DEFAULT false,
  "row_count" bigint NOT NULL DEFAULT 0,
  "empty_full_sync_reviewed" boolean NOT NULL DEFAULT false,
  "failure_code" varchar,
  "tombstone_count" bigint NOT NULL DEFAULT 0
);

CREATE TABLE "audio_subtitle_lines" (
  "revision_id" varchar(36) NOT NULL,
  "story_id" varchar(36) NOT NULL,
  "position" int NOT NULL,
  "text" text NOT NULL,
  "start_seconds" numeric,
  "timing_mode" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "story_id", "position")
);

CREATE TABLE "audio_place_odii_links" (
  "place_id" varchar(36) NOT NULL,
  "spot_id" varchar(36) NOT NULL,
  "match_method" varchar NOT NULL,
  "confidence" numeric,
  "review_status" varchar NOT NULL DEFAULT 'APPROVED',
  "verified_at" timestamp,
  PRIMARY KEY ("place_id", "spot_id")
);

CREATE TABLE "audio_story_content_tag_versions" (
  "revision_id" varchar(36) NOT NULL,
  "story_id" varchar(36) NOT NULL,
  "position" int NOT NULL,
  "label" varchar NOT NULL,
  "score" numeric NOT NULL,
  "source" varchar(32) NOT NULL,
  "algorithm_version" varchar NOT NULL,
  "source_hash" varchar NOT NULL,
  "generated_at" timestamp NOT NULL,
  PRIMARY KEY ("revision_id", "story_id", "position")
);

CREATE TABLE "audio_story_play_events" (
  "id" varchar(36) PRIMARY KEY,
  "story_id" varchar NOT NULL,
  "occurred_at" timestamp NOT NULL
);

CREATE TABLE "insights_visitor_observations" (
  "revision_id" varchar(36) NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "basis_date" date NOT NULL,
  "visitor_type" varchar NOT NULL,
  "provider" varchar NOT NULL,
  "spatial_level" varchar NOT NULL,
  "visitor_count" bigint NOT NULL,
  "source_observed_at" timestamp,
  "fetched_at" timestamp NOT NULL,
  PRIMARY KEY ("revision_id", "region_id", "basis_date", "visitor_type")
);

CREATE TABLE "insights_tourism_targets" (
  "id" varchar(36) PRIMARY KEY,
  "provider" varchar NOT NULL,
  "source_target_key" varchar NOT NULL,
  "region_id" varchar(36) NOT NULL,
  "source_name" varchar NOT NULL
);

CREATE TABLE "insights_target_place_links" (
  "target_id" varchar(36) PRIMARY KEY,
  "place_id" varchar(36) NOT NULL,
  "match_method" varchar NOT NULL,
  "verified_at" timestamp
);

CREATE TABLE "insights_concentration_observations" (
  "revision_id" varchar(36) NOT NULL,
  "target_id" varchar(36) NOT NULL,
  "basis_date" date NOT NULL,
  "metric_type" varchar NOT NULL,
  "value" numeric NOT NULL,
  "unit" varchar NOT NULL,
  "source_observed_at" timestamp,
  "fetched_at" timestamp NOT NULL,
  PRIMARY KEY ("revision_id", "target_id", "basis_date", "metric_type")
);

CREATE TABLE "discovery_explorations" (
  "id" varchar(36) PRIMARY KEY,
  "owner_member_id" varchar(36),
  "owner_guest_id" varchar(36),
  "state_version" int NOT NULL,
  "board" text,
  "pinned_refs" text NOT NULL,
  "excluded_refs" text NOT NULL,
  "region_id" varchar(36),
  "expires_at" timestamp,
  "deleted_at" timestamp,
  "created_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL
);

CREATE TABLE "discovery_runs" (
  "id" varchar(36) PRIMARY KEY,
  "exploration_id" varchar(36) NOT NULL,
  "actor_key" varchar NOT NULL,
  "base_version" int NOT NULL,
  "status" varchar(32) NOT NULL,
  "stage" varchar,
  "outcome" varchar,
  "clarification" text,
  "created_at" timestamp NOT NULL,
  "deadline_at" timestamp NOT NULL,
  "lease_expires_at" timestamp,
  "started_at" timestamp,
  "generation" int NOT NULL,
  "error_code" varchar,
  "degraded_reason" varchar,
  "retry_after_ms" bigint NOT NULL DEFAULT 0,
  "engine" varchar NOT NULL
);

CREATE TABLE "journey_run_ai_bindings" (
  "run_id" varchar(36) PRIMARY KEY,
  "plan_hash" varchar(80) NOT NULL,
  "last_ordinal" int NOT NULL DEFAULT 0,
  "last_stage" varchar(32),
  "bound_at" timestamp NOT NULL,
  "expires_at" timestamp NOT NULL,
  "updated_at" timestamp NOT NULL
);

CREATE TABLE "journey_query_grants" (
  "token_hash" char(64) PRIMARY KEY,
  "run_id" varchar(36) UNIQUE NOT NULL,
  "plan_hash" varchar(80) NOT NULL,
  "filters" text NOT NULL,
  "canonical_fields" text NOT NULL,
  "versions" text NOT NULL,
  "max_places" int NOT NULL,
  "created_at" timestamp NOT NULL,
  "expires_at" timestamp NOT NULL,
  "consumed_at" timestamp
);

CREATE TABLE "discovery_run_commands" (
  "actor_key" varchar NOT NULL,
  "operation" varchar NOT NULL,
  "command_key" varchar(36) NOT NULL,
  "request_hash" varchar NOT NULL,
  "run_id" varchar(36) NOT NULL,
  "result_status" varchar(32) NOT NULL,
  "result_stage" varchar,
  "result_outcome" varchar,
  "result_generation" int NOT NULL,
  "created_at" timestamp NOT NULL,
  "expires_at" timestamp NOT NULL,
  PRIMARY KEY ("actor_key", "operation", "command_key")
);

CREATE TABLE "discovery_proposals" (
  "id" varchar(36) PRIMARY KEY,
  "run_id" varchar(36) UNIQUE NOT NULL,
  "exploration_id" varchar(36) NOT NULL,
  "base_version" int NOT NULL,
  "ordered_refs" text NOT NULL,
  "reasons" text NOT NULL,
  "evidence" text NOT NULL,
  "expires_at" timestamp NOT NULL,
  "status" varchar(32) NOT NULL
);

CREATE TABLE "discovery_turns" (
  "id" varchar(36) PRIMARY KEY,
  "exploration_id" varchar(36) NOT NULL,
  "client_turn_id" varchar(36) NOT NULL,
  "query" text NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "journey_saved_journeys" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "source_exploration_id" varchar(36),
  "source_version" int NOT NULL,
  "saved_at" timestamp NOT NULL,
  "title" varchar NOT NULL,
  "snapshot" text NOT NULL,
  "snapshot_hash" varchar NOT NULL
);

CREATE TABLE "journey_saved_resources" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "resource_type" varchar(32) NOT NULL,
  "resource_id" varchar(36) NOT NULL,
  "saved_at" timestamp NOT NULL
);

CREATE TABLE "journey_saved_places" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "place_id" varchar NOT NULL,
  "saved_at" timestamp NOT NULL
);

CREATE TABLE "journey_saved_odii_stories" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "story_id" varchar NOT NULL,
  "saved_at" timestamp NOT NULL
);

CREATE TABLE "community_visit_reviews" (
  "id" varchar(36) PRIMARY KEY,
  "member_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "text" text NOT NULL,
  "status" varchar(32) NOT NULL,
  "created_at" timestamp NOT NULL,
  "deleted_at" timestamp
);

CREATE TABLE "community_review_likes" (
  "review_id" varchar(36) NOT NULL,
  "member_id" varchar(36) NOT NULL,
  "created_at" timestamp NOT NULL,
  PRIMARY KEY ("review_id", "member_id")
);

CREATE TABLE "community_review_reports" (
  "id" varchar(36) PRIMARY KEY,
  "review_id" varchar(36) NOT NULL,
  "reporter_member_id" varchar(36) NOT NULL,
  "reason" varchar NOT NULL,
  "detail" text,
  "status" varchar(32) NOT NULL,
  "created_at" timestamp NOT NULL,
  "resolved_at" timestamp
);

CREATE TABLE "community_review_moderation_actions" (
  "id" varchar(36) PRIMARY KEY,
  "review_id" varchar(36) NOT NULL,
  "actor_type" varchar NOT NULL,
  "actor_ref" varchar,
  "previous_status" varchar(32) NOT NULL,
  "next_status" varchar(32) NOT NULL,
  "reason" varchar NOT NULL,
  "created_at" timestamp NOT NULL
);

CREATE TABLE "operations_idempotency" (
  "actor_key" varchar NOT NULL,
  "operation" varchar NOT NULL,
  "key" varchar(36) NOT NULL,
  "request_hash" varchar NOT NULL,
  "response_status" int NOT NULL,
  "response_body" text,
  "expires_at" timestamp NOT NULL,
  PRIMARY KEY ("actor_key", "operation", "key")
);

CREATE TABLE "operations_admission" (
  "scope_key" varchar PRIMARY KEY,
  "window_start" timestamp NOT NULL,
  "consumed" int NOT NULL,
  "active_count" int NOT NULL
);

CREATE TABLE "operations_admission_audit" (
  "id" varchar(36) PRIMARY KEY,
  "scope_key" varchar NOT NULL,
  "operation" varchar NOT NULL,
  "subject_type" varchar NOT NULL,
  "window_start" timestamp NOT NULL,
  "decision" varchar NOT NULL,
  "reason" varchar,
  "limit_value" int NOT NULL,
  "consumed_after" int NOT NULL,
  "active_after" int NOT NULL,
  "retry_after_ms" bigint NOT NULL,
  "occurred_at" timestamp NOT NULL
);

CREATE TABLE "operations_sync_schedules" (
  "dataset" varchar PRIMARY KEY,
  "timezone" varchar NOT NULL,
  "local_time" varchar NOT NULL,
  "enabled" boolean NOT NULL,
  "next_due_at" timestamp NOT NULL
);

CREATE TABLE "operations_sync_runs" (
  "id" varchar(36) PRIMARY KEY,
  "dataset" varchar NOT NULL,
  "scope" varchar NOT NULL DEFAULT 'ALL',
  "requested_at" timestamp,
  "scheduled_for" timestamp NOT NULL,
  "attempt" int NOT NULL,
  "status" varchar(32) NOT NULL,
  "revision_id" varchar(36),
  "started_at" timestamp,
  "finished_at" timestamp,
  "next_attempt_at" timestamp,
  "error_code" varchar,
  "counts" text,
  "current_stage" varchar,
  "progress_completed" bigint,
  "progress_total" bigint
);

CREATE TABLE "operations_sync_failures" (
  "id" varchar(36) PRIMARY KEY,
  "run_id" varchar(36) NOT NULL,
  "occurred_at" timestamp NOT NULL,
  "endpoint" varchar,
  "content_id" varchar,
  "error_code" varchar NOT NULL,
  "message" varchar NOT NULL,
  "retryable" boolean NOT NULL
);

CREATE TABLE "operations_sync_checkpoints" (
  "run_id" varchar(36) NOT NULL,
  "partition_key" varchar NOT NULL,
  "next_page" int,
  "source_cursor" varchar,
  "expected_total" int,
  "seen_count" int NOT NULL,
  "last_source_modified" varchar,
  "last_external_id" varchar,
  PRIMARY KEY ("run_id", "partition_key")
);

CREATE TABLE "operations_sync_leases" (
  "dataset" varchar PRIMARY KEY,
  "owner_token" varchar NOT NULL,
  "generation" int NOT NULL,
  "lease_until" timestamp NOT NULL
);

CREATE TABLE "operations_sync_watermarks" (
  "dataset" varchar PRIMARY KEY,
  "source_modified_at" varchar,
  "external_id" varchar,
  "last_full_success_at" timestamp,
  "last_success_at" timestamp,
  "revision_id" varchar(36) NOT NULL
);

CREATE TABLE "operations_sync_quarantine" (
  "run_id" varchar(36) NOT NULL,
  "record_key" varchar NOT NULL,
  "error_code" varchar NOT NULL,
  "payload_hash" varchar NOT NULL,
  "redacted_payload" text,
  "expires_at" timestamp NOT NULL,
  PRIMARY KEY ("run_id", "record_key")
);

CREATE TABLE "ai_corpus_revisions" (
  "revision_id" varchar PRIMARY KEY,
  "manifest_hash" varchar UNIQUE NOT NULL,
  "source_revision" varchar NOT NULL,
  "state" varchar NOT NULL,
  "embedding_profile_id" varchar NOT NULL,
  "chunker_version" varchar NOT NULL,
  "dictionary_version" varchar NOT NULL,
  "document_count" int NOT NULL,
  "chunk_count" int NOT NULL,
  "created_at" timestamp NOT NULL,
  "activated_at" timestamp
);

CREATE TABLE "ai_active_corpus" (
  "singleton_id" int PRIMARY KEY,
  "revision_id" varchar UNIQUE NOT NULL,
  "revocation_sequence" bigint NOT NULL,
  "activated_at" timestamp NOT NULL
);

CREATE TABLE "ai_documents" (
  "revision_id" varchar NOT NULL,
  "document_id" varchar(36) NOT NULL,
  "place_id" varchar(36) NOT NULL,
  "source_type" varchar NOT NULL,
  "source_id" varchar NOT NULL,
  "source_revision" varchar NOT NULL,
  "title" varchar NOT NULL,
  "published_at" timestamp,
  "collected_at" timestamp NOT NULL,
  "license_code" varchar NOT NULL,
  "region_code" varchar NOT NULL,
  "category_code" varchar NOT NULL,
  "content_hash" varchar NOT NULL,
  "normalized_text" text NOT NULL,
  "eligibility_status" varchar NOT NULL,
  PRIMARY KEY ("revision_id", "document_id")
);

CREATE TABLE "ai_chunks" (
  "revision_id" varchar NOT NULL,
  "chunk_id" varchar(36) NOT NULL,
  "document_id" varchar(36) NOT NULL,
  "ordinal" int NOT NULL,
  "start_offset" int NOT NULL,
  "end_offset" int NOT NULL,
  "chunk_text" text NOT NULL,
  "content_hash" varchar NOT NULL,
  "search_text" text NOT NULL,
  PRIMARY KEY ("revision_id", "chunk_id")
);

CREATE TABLE "ai_embeddings" (
  "revision_id" varchar NOT NULL,
  "chunk_id" varchar(36) NOT NULL,
  "embedding_profile_id" varchar NOT NULL,
  "embedding" text NOT NULL,
  "normalized" boolean NOT NULL,
  PRIMARY KEY ("revision_id", "chunk_id", "embedding_profile_id")
);

CREATE TABLE "ai_revocation_events" (
  "sequence" bigint PRIMARY KEY,
  "scope" varchar NOT NULL,
  "source_type" varchar,
  "source_id" varchar,
  "source_revision" varchar,
  "place_id" varchar(36),
  "revoked_at" timestamp NOT NULL,
  "reason_code" varchar NOT NULL
);

CREATE TABLE "ai_source_revocations" (
  "source_type" varchar NOT NULL,
  "source_id" varchar NOT NULL,
  "source_revision" varchar NOT NULL,
  "last_sequence" bigint UNIQUE NOT NULL,
  "revoked_at" timestamp NOT NULL,
  PRIMARY KEY ("source_type", "source_id", "source_revision")
);

CREATE TABLE "ai_place_revocations" (
  "place_id" varchar(36) PRIMARY KEY,
  "last_sequence" bigint UNIQUE NOT NULL,
  "revoked_at" timestamp NOT NULL
);

CREATE TABLE "ai_corpus_sync_runs" (
  "run_id" varchar(36) PRIMARY KEY,
  "revision_id" varchar NOT NULL,
  "manifest_hash" varchar NOT NULL,
  "state" varchar NOT NULL,
  "failure_stage" varchar,
  "document_count" int NOT NULL,
  "chunk_count" int NOT NULL,
  "embedding_count" int NOT NULL,
  "started_at" timestamp NOT NULL,
  "finished_at" timestamp,
  "error_code" varchar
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

CREATE TABLE "planner_catalog" (
  "public_id" varchar PRIMARY KEY,
  "revision_id" varchar(36) NOT NULL,
  "provider" text NOT NULL,
  "category" text NOT NULL,
  "data_as_of" date NOT NULL,
  "name" text NOT NULL,
  "address" text NOT NULL,
  "region_code" text NOT NULL,
  "lat" double NOT NULL,
  "lng" double NOT NULL,
  "terms" text NOT NULL,
  "active" boolean NOT NULL DEFAULT true
);

CREATE TABLE "planner_grid" (
  "level" integer NOT NULL,
  "category" text NOT NULL,
  "cell_id" text NOT NULL,
  "lat" double NOT NULL,
  "lng" double NOT NULL,
  "total" integer NOT NULL,
  PRIMARY KEY ("level", "category", "cell_id")
);

CREATE TABLE "planner_turns" (
  "id" BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
  "owner_id" varchar(36) NOT NULL,
  "plan_id" varchar(36) NOT NULL,
  "thread_id" varchar(36) NOT NULL,
  "op_id" varchar(36) NOT NULL,
  "day_id" varchar(36) NOT NULL,
  "fingerprint" bytea NOT NULL,
  "question" varchar(500) NOT NULL,
  "state" text NOT NULL,
  "response" text,
  "created_at" timestamp NOT NULL DEFAULT (now())
);

CREATE TABLE "diary_art" (
  "job_id" varchar(36) NOT NULL,
  "page" smallint NOT NULL,
  "mime" text NOT NULL,
  "content" bytea NOT NULL,
  PRIMARY KEY ("job_id", "page")
);



























































































































































COMMENT ON TABLE "discovery_explorations" IS 'Executable DDL must enforce exactly one owner: (owner_member_id IS NULL) <> (owner_guest_id IS NULL).';

COMMENT ON TABLE "discovery_runs" IS 'Executable DDL must enforce status/stage/outcome compatibility and partial unique indexes: one QUEUED or RUNNING run per exploration and per actor_key.';


COMMENT ON TABLE "discovery_run_commands" IS 'Durable command receipt. The executable migration enforces the operation/stage allowlists, positive generation, expiry, and composite primary key.';






COMMENT ON TABLE "operations_sync_runs" IS 'Latest-run migration index uses (dataset, COALESCE(started_at, scheduled_for) DESC, id DESC).';
















ALTER TABLE "identity_oauth_states" ADD FOREIGN KEY ("exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "identity_exploration_grants" ADD FOREIGN KEY ("exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "discovery_explorations" ADD FOREIGN KEY ("owner_member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "discovery_explorations" ADD FOREIGN KEY ("owner_guest_id") REFERENCES "identity_guests" ("id");

ALTER TABLE "discovery_explorations" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "journey_saved_journeys" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "journey_saved_journeys" ADD FOREIGN KEY ("source_exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "community_visit_reviews" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "community_visit_reviews" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "community_review_likes" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "community_review_reports" ADD FOREIGN KEY ("reporter_member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "audio_place_odii_links" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "audio_revision_stages" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "insights_visitor_observations" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "insights_visitor_observations" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "insights_tourism_targets" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "insights_target_place_links" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "insights_concentration_observations" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "insights_concentration_observations" ADD FOREIGN KEY ("target_id") REFERENCES "insights_tourism_targets" ("id");

ALTER TABLE "operations_sync_runs" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "operations_sync_watermarks" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_place_public_ids" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_external_places" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_external_places" ADD FOREIGN KEY ("public_place_id") REFERENCES "catalog_place_public_ids" ("public_id");

ALTER TABLE "k_content_place_relations" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "k_content_research_jobs" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "selected_discovery_public_items" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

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

ALTER TABLE "trip_stops" ADD FOREIGN KEY ("place_public_id") REFERENCES "planner_catalog" ("public_id");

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

ALTER TABLE "planner_turns" ADD FOREIGN KEY ("owner_id") REFERENCES "identity_members" ("id") ON DELETE CASCADE;

ALTER TABLE "planner_turns" ADD FOREIGN KEY ("plan_id") REFERENCES "trip_plans" ("id") ON DELETE CASCADE;

ALTER TABLE "diary_art" ADD FOREIGN KEY ("job_id") REFERENCES "diary_jobs" ("id") ON DELETE CASCADE;

ALTER TABLE "identity_external_accounts" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "identity_sessions" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "identity_oauth_states" ADD FOREIGN KEY ("guest_id") REFERENCES "identity_guests" ("id");

ALTER TABLE "identity_exploration_grants" ADD FOREIGN KEY ("member_id") REFERENCES "identity_members" ("id");

ALTER TABLE "identity_admin_access_token_revocations" ADD FOREIGN KEY ("admin_id") REFERENCES "identity_admin_accounts" ("id");

ALTER TABLE "catalog_regions" ADD FOREIGN KEY ("parent_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "catalog_region_source_codes" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "catalog_region_boundaries" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "catalog_dataset_revisions" ADD FOREIGN KEY ("base_revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_active_datasets" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_place_sources" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_place_versions" ADD FOREIGN KEY ("region_id") REFERENCES "catalog_regions" ("id");

ALTER TABLE "catalog_kto_korean_content_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_kto_korean_content_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_kto_korean_intro_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_kto_korean_intro_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_kto_korean_info_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_kto_korean_info_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_place_image_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_place_image_versions" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_place_image_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_hanok_detail_versions" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "catalog_hanok_detail_versions" ADD FOREIGN KEY ("place_id") REFERENCES "catalog_place_identity" ("id");

ALTER TABLE "catalog_hanok_detail_versions" ADD FOREIGN KEY ("source_ref_id") REFERENCES "catalog_place_sources" ("id");

ALTER TABLE "catalog_place_content_tag_versions" ADD FOREIGN KEY ("revision_id", "place_id") REFERENCES "catalog_place_versions" ("revision_id", "place_id");

ALTER TABLE "map_place_read_projection" ADD FOREIGN KEY ("revision_id", "place_id") REFERENCES "catalog_place_versions" ("revision_id", "place_id");

ALTER TABLE "map_place_category_projection" ADD FOREIGN KEY ("revision_id", "place_id") REFERENCES "catalog_place_versions" ("revision_id", "place_id");

ALTER TABLE "map_scope_count_projection" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "map_projection_publications" ADD FOREIGN KEY ("revision_id") REFERENCES "catalog_dataset_revisions" ("id");

ALTER TABLE "selected_discovery_checkpoints" ADD FOREIGN KEY ("run_id") REFERENCES "selected_discovery_runs" ("id");

ALTER TABLE "selected_discovery_revisions" ADD FOREIGN KEY ("id") REFERENCES "selected_discovery_runs" ("id");

ALTER TABLE "selected_discovery_revisions" ADD FOREIGN KEY ("base_revision_id") REFERENCES "selected_discovery_revisions" ("id");

ALTER TABLE "selected_discovery_candidates" ADD FOREIGN KEY ("revision_id") REFERENCES "selected_discovery_revisions" ("id");

ALTER TABLE "selected_discovery_quarantines" ADD FOREIGN KEY ("revision_id") REFERENCES "selected_discovery_revisions" ("id");

ALTER TABLE "selected_discovery_public_items" ADD FOREIGN KEY ("revision_id") REFERENCES "selected_discovery_revisions" ("id");

ALTER TABLE "selected_discovery_active" ADD FOREIGN KEY ("revision_id") REFERENCES "selected_discovery_revisions" ("id");

ALTER TABLE "k_content_validation_runs" ADD FOREIGN KEY ("job_id") REFERENCES "k_content_research_jobs" ("id");

ALTER TABLE "k_content_validation_reviews" ADD FOREIGN KEY ("validation_run_id") REFERENCES "k_content_validation_runs" ("id");

ALTER TABLE "k_content_validation_reviews" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_validation_audit" ADD FOREIGN KEY ("validation_run_id") REFERENCES "k_content_validation_runs" ("id");

ALTER TABLE "k_content_validation_audit" ADD FOREIGN KEY ("review_id") REFERENCES "k_content_validation_reviews" ("id");

ALTER TABLE "k_content_research_runs" ADD FOREIGN KEY ("job_id") REFERENCES "k_content_research_jobs" ("id");

ALTER TABLE "k_content_research_evidence" ADD FOREIGN KEY ("job_id") REFERENCES "k_content_research_jobs" ("id");

ALTER TABLE "k_content_research_receipts" ADD FOREIGN KEY ("job_id") REFERENCES "k_content_research_jobs" ("id");

ALTER TABLE "k_content_research_events" ADD FOREIGN KEY ("job_id") REFERENCES "k_content_research_jobs" ("id");

ALTER TABLE "k_content_aliases" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_metadata_sources" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_units" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_party_aliases" ADD FOREIGN KEY ("party_id") REFERENCES "k_content_creative_parties" ("id");

ALTER TABLE "k_content_credits" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_credits" ADD FOREIGN KEY ("party_id") REFERENCES "k_content_creative_parties" ("id");

ALTER TABLE "k_content_credits" ADD FOREIGN KEY ("source_id") REFERENCES "k_content_metadata_sources" ("id");

ALTER TABLE "k_content_place_relations" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_relation_evidence" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_appearance_contexts" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_appearance_contexts" ADD FOREIGN KEY ("unit_id") REFERENCES "k_content_units" ("id");

ALTER TABLE "k_content_appearance_contexts" ADD FOREIGN KEY ("evidence_id") REFERENCES "k_content_relation_evidence" ("id");

ALTER TABLE "k_content_tag_aliases" ADD FOREIGN KEY ("tag_id") REFERENCES "k_content_tags" ("id");

ALTER TABLE "k_content_work_tags" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_work_tags" ADD FOREIGN KEY ("tag_id") REFERENCES "k_content_tags" ("id");

ALTER TABLE "k_content_work_tags" ADD FOREIGN KEY ("source_id") REFERENCES "k_content_metadata_sources" ("id");

ALTER TABLE "k_content_relation_tags" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_relation_tags" ADD FOREIGN KEY ("tag_id") REFERENCES "k_content_tags" ("id");

ALTER TABLE "k_content_relation_tags" ADD FOREIGN KEY ("evidence_id") REFERENCES "k_content_relation_evidence" ("id");

ALTER TABLE "k_content_tag_candidates" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_tag_candidates" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_tag_candidates" ADD FOREIGN KEY ("source_id") REFERENCES "k_content_metadata_sources" ("id");

ALTER TABLE "k_content_tag_candidates" ADD FOREIGN KEY ("evidence_id") REFERENCES "k_content_relation_evidence" ("id");

ALTER TABLE "k_content_tag_candidates" ADD FOREIGN KEY ("resolved_tag_id") REFERENCES "k_content_tags" ("id");

ALTER TABLE "k_content_work_summary_points" ADD FOREIGN KEY ("k_content_id") REFERENCES "k_contents" ("id");

ALTER TABLE "k_content_work_summary_points" ADD FOREIGN KEY ("source_id") REFERENCES "k_content_metadata_sources" ("id");

ALTER TABLE "k_content_relation_summary_points" ADD FOREIGN KEY ("relation_id") REFERENCES "k_content_place_relations" ("id");

ALTER TABLE "k_content_relation_summary_points" ADD FOREIGN KEY ("evidence_id") REFERENCES "k_content_relation_evidence" ("id");

ALTER TABLE "audio_odii_stories" ADD FOREIGN KEY ("spot_id") REFERENCES "audio_odii_spots" ("id");

ALTER TABLE "audio_spot_versions" ADD FOREIGN KEY ("spot_id") REFERENCES "audio_odii_spots" ("id");

ALTER TABLE "audio_story_versions" ADD FOREIGN KEY ("story_id") REFERENCES "audio_odii_stories" ("id");

ALTER TABLE "audio_story_versions" ADD FOREIGN KEY ("spot_id") REFERENCES "audio_odii_spots" ("id");

ALTER TABLE "audio_subtitle_lines" ADD FOREIGN KEY ("story_id") REFERENCES "audio_odii_stories" ("id");

ALTER TABLE "audio_place_odii_links" ADD FOREIGN KEY ("spot_id") REFERENCES "audio_odii_spots" ("id");

ALTER TABLE "audio_story_content_tag_versions" ADD FOREIGN KEY ("revision_id", "story_id") REFERENCES "audio_story_versions" ("revision_id", "story_id");

ALTER TABLE "insights_target_place_links" ADD FOREIGN KEY ("target_id") REFERENCES "insights_tourism_targets" ("id");

ALTER TABLE "discovery_runs" ADD FOREIGN KEY ("exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "discovery_run_commands" ADD FOREIGN KEY ("run_id") REFERENCES "discovery_runs" ("id");

ALTER TABLE "journey_query_grants" ADD FOREIGN KEY ("run_id") REFERENCES "discovery_runs" ("id");

ALTER TABLE "journey_run_ai_bindings" ADD FOREIGN KEY ("run_id") REFERENCES "discovery_runs" ("id");

ALTER TABLE "discovery_proposals" ADD FOREIGN KEY ("run_id") REFERENCES "discovery_runs" ("id");

ALTER TABLE "discovery_proposals" ADD FOREIGN KEY ("exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "discovery_turns" ADD FOREIGN KEY ("exploration_id") REFERENCES "discovery_explorations" ("id");

ALTER TABLE "community_review_likes" ADD FOREIGN KEY ("review_id") REFERENCES "community_visit_reviews" ("id");

ALTER TABLE "community_review_reports" ADD FOREIGN KEY ("review_id") REFERENCES "community_visit_reviews" ("id");

ALTER TABLE "community_review_moderation_actions" ADD FOREIGN KEY ("review_id") REFERENCES "community_visit_reviews" ("id");

ALTER TABLE "operations_sync_checkpoints" ADD FOREIGN KEY ("run_id") REFERENCES "operations_sync_runs" ("id");

ALTER TABLE "operations_sync_quarantine" ADD FOREIGN KEY ("run_id") REFERENCES "operations_sync_runs" ("id");

ALTER TABLE "operations_sync_failures" ADD FOREIGN KEY ("run_id") REFERENCES "operations_sync_runs" ("id");

ALTER TABLE "ai_active_corpus" ADD FOREIGN KEY ("revision_id") REFERENCES "ai_corpus_revisions" ("revision_id");

ALTER TABLE "ai_documents" ADD FOREIGN KEY ("revision_id") REFERENCES "ai_corpus_revisions" ("revision_id");

ALTER TABLE "ai_chunks" ADD FOREIGN KEY ("revision_id", "document_id") REFERENCES "ai_documents" ("revision_id", "document_id");

ALTER TABLE "ai_embeddings" ADD FOREIGN KEY ("revision_id", "chunk_id") REFERENCES "ai_chunks" ("revision_id", "chunk_id");

ALTER TABLE "ai_corpus_sync_runs" ADD FOREIGN KEY ("revision_id") REFERENCES "ai_corpus_revisions" ("revision_id");

ALTER TABLE "ai_source_revocations" ADD FOREIGN KEY ("last_sequence") REFERENCES "ai_revocation_events" ("sequence");

ALTER TABLE "ai_place_revocations" ADD FOREIGN KEY ("last_sequence") REFERENCES "ai_revocation_events" ("sequence");
