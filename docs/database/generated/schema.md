# PostgreSQL catalog snapshot

Generated from disposable PostgreSQL 17/PostGIS and Flyway. Do not edit.

## onmaru.ai_source_revision_associations

| Column | Type | Nullable | Default |
|---|---|---|---|
| public_id | character varying (varchar) | NO |  |
| place_id | uuid (uuid) | NO |  |
| revision_id | uuid (uuid) | NO |  |

- `ai_source_revision_associations_pkey` (p): `PRIMARY KEY (public_id, revision_id)`
- Index `ai_source_revision_associations_pkey`: `CREATE UNIQUE INDEX ai_source_revision_associations_pkey ON onmaru.ai_source_revision_associations USING btree (public_id, revision_id)`

## onmaru.ai_source_revocation_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| sequence | bigint (int8) | NO |  |
| scope | character varying (varchar) | NO |  |
| source_type | character varying (varchar) | YES |  |
| source_id | character varying (varchar) | YES |  |
| source_revision | character varying (varchar) | YES |  |
| place_id | uuid (uuid) | YES |  |
| revoked_at | timestamp with time zone (timestamptz) | NO |  |
| reason_code | character varying (varchar) | NO |  |

- `ai_source_revocation_events_pkey` (p): `PRIMARY KEY (sequence)`
- `ai_source_revocation_events_scope_check` (c): `CHECK (scope::text = ANY (ARRAY['PLACE'::character varying, 'SOURCE_REVISION'::character varying]::text[]))`
- `ai_source_revocation_events_sequence_check` (c): `CHECK (sequence > 0)`
- `ai_source_revocation_target_ck` (c): `CHECK (scope::text = 'PLACE'::text AND place_id IS NOT NULL AND source_type IS NULL AND source_id IS NULL AND source_revision IS NULL OR scope::text = 'SOURCE_REVISION'::text AND place_id IS NULL AND source_type IS NOT NULL AND source_id IS NOT NULL AND source_revision IS NOT NULL)`
- Index `ai_source_revocation_events_pkey`: `CREATE UNIQUE INDEX ai_source_revocation_events_pkey ON onmaru.ai_source_revocation_events USING btree (sequence)`
- Index `ai_source_revocation_events_target_idx`: `CREATE INDEX ai_source_revocation_events_target_idx ON onmaru.ai_source_revocation_events USING btree (scope, source_type, source_id, source_revision)`

## onmaru.ai_source_revocation_snapshot_places

| Column | Type | Nullable | Default |
|---|---|---|---|
| snapshot_id | uuid (uuid) | NO |  |
| public_id | character varying (varchar) | NO |  |

- `ai_source_revocation_snapshot_places_pkey` (p): `PRIMARY KEY (snapshot_id, public_id)`
- `ai_source_revocation_snapshot_places_snapshot_id_fkey` (f): `FOREIGN KEY (snapshot_id) REFERENCES onmaru.ai_source_revocation_snapshots(snapshot_id) ON DELETE CASCADE`
- Index `ai_source_revocation_snapshot_places_pkey`: `CREATE UNIQUE INDEX ai_source_revocation_snapshot_places_pkey ON onmaru.ai_source_revocation_snapshot_places USING btree (snapshot_id, public_id)`

## onmaru.ai_source_revocation_snapshots

| Column | Type | Nullable | Default |
|---|---|---|---|
| snapshot_id | uuid (uuid) | NO |  |
| watermark | bigint (int8) | NO |  |
| active_revision_id | uuid (uuid) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `ai_source_revocation_snapshots_pkey` (p): `PRIMARY KEY (snapshot_id)`
- `ai_source_revocation_snapshots_watermark_check` (c): `CHECK (watermark >= 0)`
- Index `ai_source_revocation_snapshots_pkey`: `CREATE UNIQUE INDEX ai_source_revocation_snapshots_pkey ON onmaru.ai_source_revocation_snapshots USING btree (snapshot_id)`

## onmaru.ai_source_revocation_state

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | smallint (int2) | NO |  |
| sequence | bigint (int8) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `ai_source_revocation_state_id_check` (c): `CHECK (id = 1)`
- `ai_source_revocation_state_pkey` (p): `PRIMARY KEY (id)`
- `ai_source_revocation_state_sequence_check` (c): `CHECK (sequence >= 0)`
- Index `ai_source_revocation_state_pkey`: `CREATE UNIQUE INDEX ai_source_revocation_state_pkey ON onmaru.ai_source_revocation_state USING btree (id)`

## onmaru.audio_odii_spots

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| provider | character varying (varchar) | NO |  |
| tid | character varying (varchar) | NO |  |
| tlid | character varying (varchar) | NO |  |
| lang_code | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| public_id | uuid (uuid) | YES |  |

- `audio_odii_spots_lang_code_ck` (c): `CHECK (btrim(lang_code::text) <> ''::text)`
- `audio_odii_spots_pkey` (p): `PRIMARY KEY (id)`
- `audio_odii_spots_provider_ck` (c): `CHECK (btrim(provider::text) <> ''::text)`
- `audio_odii_spots_provider_tid_tlid_uq` (u): `UNIQUE (provider, tid, tlid)`
- `audio_odii_spots_tid_ck` (c): `CHECK (btrim(tid::text) <> ''::text)`
- `audio_odii_spots_tlid_ck` (c): `CHECK (btrim(tlid::text) <> ''::text)`
- Index `audio_odii_spots_pkey`: `CREATE UNIQUE INDEX audio_odii_spots_pkey ON onmaru.audio_odii_spots USING btree (id)`
- Index `audio_odii_spots_provider_tid_tlid_uq`: `CREATE UNIQUE INDEX audio_odii_spots_provider_tid_tlid_uq ON onmaru.audio_odii_spots USING btree (provider, tid, tlid)`
- Index `audio_odii_spots_public_language_idx`: `CREATE UNIQUE INDEX audio_odii_spots_public_language_idx ON onmaru.audio_odii_spots USING btree (public_id, lang_code)`

## onmaru.audio_odii_stories

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| spot_id | uuid (uuid) | NO |  |
| provider | character varying (varchar) | NO |  |
| stid | character varying (varchar) | NO |  |
| stlid | character varying (varchar) | NO |  |
| lang_code | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| public_id | uuid (uuid) | YES |  |

- `audio_odii_stories_lang_code_ck` (c): `CHECK (btrim(lang_code::text) <> ''::text)`
- `audio_odii_stories_pkey` (p): `PRIMARY KEY (id)`
- `audio_odii_stories_provider_ck` (c): `CHECK (btrim(provider::text) <> ''::text)`
- `audio_odii_stories_provider_stid_stlid_uq` (u): `UNIQUE (provider, stid, stlid)`
- `audio_odii_stories_spot_id_fkey` (f): `FOREIGN KEY (spot_id) REFERENCES onmaru.audio_odii_spots(id)`
- `audio_odii_stories_stid_ck` (c): `CHECK (btrim(stid::text) <> ''::text)`
- `audio_odii_stories_stlid_ck` (c): `CHECK (btrim(stlid::text) <> ''::text)`
- Index `audio_odii_stories_pkey`: `CREATE UNIQUE INDEX audio_odii_stories_pkey ON onmaru.audio_odii_stories USING btree (id)`
- Index `audio_odii_stories_provider_stid_stlid_uq`: `CREATE UNIQUE INDEX audio_odii_stories_provider_stid_stlid_uq ON onmaru.audio_odii_stories USING btree (provider, stid, stlid)`
- Index `audio_odii_stories_public_language_idx`: `CREATE UNIQUE INDEX audio_odii_stories_public_language_idx ON onmaru.audio_odii_stories USING btree (public_id, lang_code)`
- Index `audio_odii_stories_spot_id_idx`: `CREATE INDEX audio_odii_stories_spot_id_idx ON onmaru.audio_odii_stories USING btree (spot_id)`

## onmaru.audio_place_odii_links

| Column | Type | Nullable | Default |
|---|---|---|---|
| place_id | uuid (uuid) | NO |  |
| spot_id | uuid (uuid) | NO |  |
| match_method | character varying (varchar) | NO |  |
| confidence | numeric (numeric) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| review_status | character varying (varchar) | NO |  |

- `audio_place_odii_links_confidence_ck` (c): `CHECK (confidence IS NULL OR confidence >= 0::numeric AND confidence <= 1::numeric)`
- `audio_place_odii_links_match_method_ck` (c): `CHECK (btrim(match_method::text) <> ''::text)`
- `audio_place_odii_links_pkey` (p): `PRIMARY KEY (place_id, spot_id)`
- `audio_place_odii_links_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `audio_place_odii_links_review_status_ck` (c): `CHECK (review_status::text = ANY (ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying]::text[]))`
- `audio_place_odii_links_reviewed_at_ck` (c): `CHECK ((review_status::text = 'PENDING'::text) = (verified_at IS NULL))`
- `audio_place_odii_links_spot_id_fkey` (f): `FOREIGN KEY (spot_id) REFERENCES onmaru.audio_odii_spots(id)`
- Index `audio_place_odii_links_one_approved_per_spot_uq`: `CREATE UNIQUE INDEX audio_place_odii_links_one_approved_per_spot_uq ON onmaru.audio_place_odii_links USING btree (spot_id) WHERE ((review_status)::text = 'APPROVED'::text)`
- Index `audio_place_odii_links_pkey`: `CREATE UNIQUE INDEX audio_place_odii_links_pkey ON onmaru.audio_place_odii_links USING btree (place_id, spot_id)`
- Index `audio_place_odii_links_spot_id_idx`: `CREATE INDEX audio_place_odii_links_spot_id_idx ON onmaru.audio_place_odii_links USING btree (spot_id)`

## onmaru.audio_revision_stages

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| ready | boolean (bool) | NO | false |
| row_count | bigint (int8) | NO | 0 |
| empty_full_sync_reviewed | boolean (bool) | NO | false |
| failure_code | character varying (varchar) | YES |  |
| tombstone_count | bigint (int8) | NO | 0 |

- `audio_revision_stages_pkey` (p): `PRIMARY KEY (revision_id)`
- `audio_revision_stages_ready_failure_ck` (c): `CHECK (NOT ready OR failure_code IS NULL)`
- `audio_revision_stages_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id) ON DELETE CASCADE`
- `audio_revision_stages_row_count_ck` (c): `CHECK (row_count >= 0)`
- `audio_revision_stages_tombstone_count_ck` (c): `CHECK (tombstone_count >= 0)`
- Index `audio_revision_stages_pkey`: `CREATE UNIQUE INDEX audio_revision_stages_pkey ON onmaru.audio_revision_stages USING btree (revision_id)`

## onmaru.audio_spot_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| spot_id | uuid (uuid) | NO |  |
| title | character varying (varchar) | NO |  |
| address | text (text) | YES |  |
| location | USER-DEFINED (geography) | YES |  |
| status | USER-DEFINED (audio_status) | NO |  |
| hash | character varying (varchar) | NO |  |
| source_modified_at | timestamp with time zone (timestamptz) | YES |  |
| observed | boolean (bool) | NO | true |
| missing_observations | integer (int4) | NO | 0 |

- `audio_spot_versions_hash_ck` (c): `CHECK (btrim(hash::text) <> ''::text)`
- `audio_spot_versions_missing_observations_ck` (c): `CHECK (missing_observations >= 0)`
- `audio_spot_versions_pkey` (p): `PRIMARY KEY (revision_id, spot_id)`
- `audio_spot_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `audio_spot_versions_spot_id_fkey` (f): `FOREIGN KEY (spot_id) REFERENCES onmaru.audio_odii_spots(id)`
- `audio_spot_versions_title_ck` (c): `CHECK (btrim(title::text) <> ''::text)`
- Index `audio_spot_versions_location_gix`: `CREATE INDEX audio_spot_versions_location_gix ON onmaru.audio_spot_versions USING gist (location)`
- Index `audio_spot_versions_pkey`: `CREATE UNIQUE INDEX audio_spot_versions_pkey ON onmaru.audio_spot_versions USING btree (revision_id, spot_id)`

## onmaru.audio_story_content_tag_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| story_id | uuid (uuid) | NO |  |
| position | integer (int4) | NO |  |
| label | character varying (varchar) | NO |  |
| score | numeric (numeric) | NO |  |
| source | USER-DEFINED (content_tag_source) | NO |  |
| algorithm_version | character varying (varchar) | NO |  |
| source_hash | character varying (varchar) | NO |  |
| generated_at | timestamp with time zone (timestamptz) | NO |  |

- `audio_story_content_tag_versions_algorithm_version_ck` (c): `CHECK (btrim(algorithm_version::text) <> ''::text)`
- `audio_story_content_tag_versions_label_ck` (c): `CHECK (btrim(label::text) <> ''::text)`
- `audio_story_content_tag_versions_pkey` (p): `PRIMARY KEY (revision_id, story_id, "position")`
- `audio_story_content_tag_versions_position_ck` (c): `CHECK ("position" >= 0 AND "position" < 7)`
- `audio_story_content_tag_versions_score_ck` (c): `CHECK (score >= 0::numeric)`
- `audio_story_content_tag_versions_source_hash_ck` (c): `CHECK (btrim(source_hash::text) <> ''::text)`
- `audio_story_content_tag_versions_story_version_fkey` (f): `FOREIGN KEY (revision_id, story_id) REFERENCES onmaru.audio_story_versions(revision_id, story_id)`
- Index `audio_story_content_tag_versions_label_uq`: `CREATE UNIQUE INDEX audio_story_content_tag_versions_label_uq ON onmaru.audio_story_content_tag_versions USING btree (revision_id, story_id, lower((label)::text))`
- Index `audio_story_content_tag_versions_lookup_idx`: `CREATE INDEX audio_story_content_tag_versions_lookup_idx ON onmaru.audio_story_content_tag_versions USING btree (label, revision_id)`
- Index `audio_story_content_tag_versions_pkey`: `CREATE UNIQUE INDEX audio_story_content_tag_versions_pkey ON onmaru.audio_story_content_tag_versions USING btree (revision_id, story_id, "position")`

## onmaru.audio_story_play_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| story_id | character varying (varchar) | NO |  |
| occurred_at | timestamp with time zone (timestamptz) | NO |  |

- `audio_story_play_events_pkey` (p): `PRIMARY KEY (id)`
- Index `audio_story_play_events_occurred_story_idx`: `CREATE INDEX audio_story_play_events_occurred_story_idx ON onmaru.audio_story_play_events USING btree (occurred_at, story_id)`
- Index `audio_story_play_events_pkey`: `CREATE UNIQUE INDEX audio_story_play_events_pkey ON onmaru.audio_story_play_events USING btree (id)`
- Index `audio_story_play_events_story_occurred_idx`: `CREATE INDEX audio_story_play_events_story_occurred_idx ON onmaru.audio_story_play_events USING btree (story_id, occurred_at)`

## onmaru.audio_story_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| story_id | uuid (uuid) | NO |  |
| spot_id | uuid (uuid) | NO |  |
| title | character varying (varchar) | NO |  |
| script | text (text) | YES |  |
| audio_url | text (text) | YES |  |
| image_url | text (text) | YES |  |
| duration_seconds | integer (int4) | YES |  |
| status | USER-DEFINED (audio_status) | NO |  |
| hash | character varying (varchar) | NO |  |
| transcript_provenance | character varying (varchar) | NO |  |
| source_modified_at | timestamp with time zone (timestamptz) | YES |  |
| observed | boolean (bool) | NO | true |
| missing_observations | integer (int4) | NO | 0 |

- `audio_story_versions_duration_seconds_ck` (c): `CHECK (duration_seconds IS NULL OR duration_seconds >= 0)`
- `audio_story_versions_hash_ck` (c): `CHECK (btrim(hash::text) <> ''::text)`
- `audio_story_versions_missing_observations_ck` (c): `CHECK (missing_observations >= 0)`
- `audio_story_versions_pkey` (p): `PRIMARY KEY (revision_id, story_id)`
- `audio_story_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `audio_story_versions_revision_spot_fkey` (f): `FOREIGN KEY (revision_id, spot_id) REFERENCES onmaru.audio_spot_versions(revision_id, spot_id)`
- `audio_story_versions_spot_id_fkey` (f): `FOREIGN KEY (spot_id) REFERENCES onmaru.audio_odii_spots(id)`
- `audio_story_versions_story_id_fkey` (f): `FOREIGN KEY (story_id) REFERENCES onmaru.audio_odii_stories(id)`
- `audio_story_versions_title_ck` (c): `CHECK (btrim(title::text) <> ''::text)`
- `audio_story_versions_transcript_provenance_ck` (c): `CHECK (transcript_provenance::text = ANY (ARRAY['OFFICIAL'::character varying, 'MISSING'::character varying]::text[]))`
- Index `audio_story_versions_active_page_idx`: `CREATE INDEX audio_story_versions_active_page_idx ON onmaru.audio_story_versions USING btree (revision_id, source_modified_at DESC, story_id) WHERE ((status = 'ACTIVE'::onmaru.audio_status) AND (source_modified_at IS NOT NULL))`
- Index `audio_story_versions_pkey`: `CREATE UNIQUE INDEX audio_story_versions_pkey ON onmaru.audio_story_versions USING btree (revision_id, story_id)`
- Index `audio_story_versions_revision_spot_idx`: `CREATE INDEX audio_story_versions_revision_spot_idx ON onmaru.audio_story_versions USING btree (revision_id, spot_id)`

## onmaru.audio_subtitle_lines

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| story_id | uuid (uuid) | NO |  |
| position | integer (int4) | NO |  |
| text | text (text) | NO |  |
| start_seconds | numeric (numeric) | YES |  |
| timing_mode | character varying (varchar) | NO |  |

- `audio_subtitle_lines_pkey` (p): `PRIMARY KEY (revision_id, story_id, "position")`
- `audio_subtitle_lines_position_ck` (c): `CHECK ("position" >= 0)`
- `audio_subtitle_lines_start_seconds_ck` (c): `CHECK (start_seconds IS NULL OR start_seconds >= 0::numeric)`
- `audio_subtitle_lines_story_version_fkey` (f): `FOREIGN KEY (revision_id, story_id) REFERENCES onmaru.audio_story_versions(revision_id, story_id)`
- `audio_subtitle_lines_text_ck` (c): `CHECK (btrim(text) <> ''::text)`
- `audio_subtitle_lines_timing_mode_ck` (c): `CHECK (timing_mode::text = ANY (ARRAY['OFFICIAL'::character varying, 'ESTIMATED'::character varying, 'NONE'::character varying]::text[]))`
- Index `audio_subtitle_lines_pkey`: `CREATE UNIQUE INDEX audio_subtitle_lines_pkey ON onmaru.audio_subtitle_lines USING btree (revision_id, story_id, "position")`

## onmaru.catalog_active_datasets

| Column | Type | Nullable | Default |
|---|---|---|---|
| dataset | character varying (varchar) | NO |  |
| revision_id | uuid (uuid) | NO |  |
| activated_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_active_datasets_pkey` (p): `PRIMARY KEY (dataset)`
- `catalog_active_datasets_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- Index `catalog_active_datasets_pkey`: `CREATE UNIQUE INDEX catalog_active_datasets_pkey ON onmaru.catalog_active_datasets USING btree (dataset)`

## onmaru.catalog_admin_curation_overrides

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| canonical_place_id | uuid (uuid) | NO |  |
| category | character varying (varchar) | NO |  |
| included | boolean (bool) | NO |  |
| badges | jsonb (jsonb) | NO | '[]'::jsonb |
| source_revision_id | uuid (uuid) | YES |  |
| version | bigint (int8) | NO |  |
| updated_by | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |
| updated_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `catalog_admin_curation_badges_ck` (c): `CHECK (jsonb_typeof(badges) = 'array'::text)`
- `catalog_admin_curation_category_ck` (c): `CHECK (category::text = ANY (ARRAY['VILLAGE'::character varying, 'STAY'::character varying, 'ROUTE'::character varying]::text[]))`
- `catalog_admin_curation_overri_canonical_place_id_category_v_key` (u): `UNIQUE (canonical_place_id, category, version)`
- `catalog_admin_curation_overrides_canonical_place_id_fkey` (f): `FOREIGN KEY (canonical_place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_admin_curation_overrides_pkey` (p): `PRIMARY KEY (id)`
- `catalog_admin_curation_overrides_source_revision_id_fkey` (f): `FOREIGN KEY (source_revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_admin_curation_overrides_updated_by_fkey` (f): `FOREIGN KEY (updated_by) REFERENCES onmaru.identity_admin_accounts(id)`
- `catalog_admin_curation_version_ck` (c): `CHECK (version > 0)`
- Index `catalog_admin_curation_latest_idx`: `CREATE INDEX catalog_admin_curation_latest_idx ON onmaru.catalog_admin_curation_overrides USING btree (canonical_place_id, category, version DESC, updated_at DESC)`
- Index `catalog_admin_curation_lookup_idx`: `CREATE INDEX catalog_admin_curation_lookup_idx ON onmaru.catalog_admin_curation_overrides USING btree (category, included, updated_at DESC)`
- Index `catalog_admin_curation_overri_canonical_place_id_category_v_key`: `CREATE UNIQUE INDEX catalog_admin_curation_overri_canonical_place_id_category_v_key ON onmaru.catalog_admin_curation_overrides USING btree (canonical_place_id, category, version)`
- Index `catalog_admin_curation_overrides_pkey`: `CREATE UNIQUE INDEX catalog_admin_curation_overrides_pkey ON onmaru.catalog_admin_curation_overrides USING btree (id)`

## onmaru.catalog_datalab_region_mappings

| Column | Type | Nullable | Default |
|---|---|---|---|
| provider | character varying (varchar) | NO | 'KTO_DATALAB'::character varying |
| dataset | character varying (varchar) | NO | 'visitor'::character varying |
| source_code | character varying (varchar) | NO |  |
| valid_from | date (date) | NO |  |
| valid_to | date (date) | YES |  |
| region_id | uuid (uuid) | NO |  |
| level | USER-DEFINED (catalog_region_level) | NO |  |
| name | character varying (varchar) | NO |  |
| source_url | text (text) | YES |  |
| source_observed_at | timestamp with time zone (timestamptz) | YES |  |
| verified_by | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| status | USER-DEFINED (datalab_region_mapping_status) | NO |  |

- `catalog_datalab_region_mappings_active_provenance_ck` (c): `CHECK (status <> 'ACTIVE'::onmaru.datalab_region_mapping_status OR source_url IS NOT NULL AND source_observed_at IS NOT NULL AND verified_by IS NOT NULL AND verified_at IS NOT NULL)`
- `catalog_datalab_region_mappings_dataset_ck` (c): `CHECK (dataset::text = 'visitor'::text)`
- `catalog_datalab_region_mappings_mapping_fk` (f): `FOREIGN KEY (provider, dataset, source_code, valid_from) REFERENCES onmaru.catalog_region_source_codes(provider, dataset, source_code, valid_from)`
- `catalog_datalab_region_mappings_name_ck` (c): `CHECK (btrim(name::text) <> ''::text)`
- `catalog_datalab_region_mappings_pkey` (p): `PRIMARY KEY (provider, dataset, source_code, valid_from)`
- `catalog_datalab_region_mappings_provider_ck` (c): `CHECK (provider::text = 'KTO_DATALAB'::text)`
- `catalog_datalab_region_mappings_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `catalog_datalab_region_mappings_region_period_excl` (x): `EXCLUDE USING gist (region_id WITH =, daterange(valid_from, COALESCE(valid_to, 'infinity'::date), '[]'::text) WITH &&)`
- `catalog_datalab_region_mappings_source_code_ck` (c): `CHECK (source_code::text ~ '^(SIDO|SIGUNGU):[^:[:space:]]+$'::text)`
- `catalog_datalab_region_mappings_source_period_excl` (x): `EXCLUDE USING gist (source_code WITH =, daterange(valid_from, COALESCE(valid_to, 'infinity'::date), '[]'::text) WITH &&)`
- `catalog_datalab_region_mappings_source_url_ck` (c): `CHECK (source_url IS NULL OR source_url ~ '^https://[^[:space:]]+$'::text)`
- `catalog_datalab_region_mappings_validity_ck` (c): `CHECK (valid_to IS NULL OR valid_to >= valid_from)`
- `catalog_datalab_region_mappings_verified_by_ck` (c): `CHECK (verified_by IS NULL OR btrim(verified_by::text) <> ''::text)`
- Index `catalog_datalab_region_mappings_pkey`: `CREATE UNIQUE INDEX catalog_datalab_region_mappings_pkey ON onmaru.catalog_datalab_region_mappings USING btree (provider, dataset, source_code, valid_from)`
- Index `catalog_datalab_region_mappings_region_period_excl`: `CREATE INDEX catalog_datalab_region_mappings_region_period_excl ON onmaru.catalog_datalab_region_mappings USING gist (region_id, daterange(valid_from, COALESCE(valid_to, 'infinity'::date), '[]'::text))`
- Index `catalog_datalab_region_mappings_source_period_excl`: `CREATE INDEX catalog_datalab_region_mappings_source_period_excl ON onmaru.catalog_datalab_region_mappings USING gist (source_code, daterange(valid_from, COALESCE(valid_to, 'infinity'::date), '[]'::text))`

## onmaru.catalog_dataset_revisions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| dataset | character varying (varchar) | NO |  |
| status | USER-DEFINED (catalog_dataset_status) | NO |  |
| base_revision_id | uuid (uuid) | YES |  |
| source_observed_at | timestamp with time zone (timestamptz) | YES |  |
| fetched_at | timestamp with time zone (timestamptz) | NO |  |
| published_at | timestamp with time zone (timestamptz) | YES |  |

- `catalog_dataset_revisions_base_revision_id_fkey` (f): `FOREIGN KEY (base_revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_dataset_revisions_pkey` (p): `PRIMARY KEY (id)`
- `catalog_dataset_revisions_published_at_ck` (c): `CHECK (status <> 'PUBLISHED'::onmaru.catalog_dataset_status OR published_at IS NOT NULL)`
- Index `catalog_dataset_revisions_dataset_id_uq`: `CREATE UNIQUE INDEX catalog_dataset_revisions_dataset_id_uq ON onmaru.catalog_dataset_revisions USING btree (dataset, id)`
- Index `catalog_dataset_revisions_dataset_status_idx`: `CREATE INDEX catalog_dataset_revisions_dataset_status_idx ON onmaru.catalog_dataset_revisions USING btree (dataset, status)`
- Index `catalog_dataset_revisions_pkey`: `CREATE UNIQUE INDEX catalog_dataset_revisions_pkey ON onmaru.catalog_dataset_revisions USING btree (id)`
- Index `catalog_dataset_revisions_retention_inactive_idx`: `CREATE INDEX catalog_dataset_revisions_retention_inactive_idx ON onmaru.catalog_dataset_revisions USING btree (dataset, published_at, id) WHERE (status <> 'PUBLISHED'::onmaru.catalog_dataset_status)`

## onmaru.catalog_external_places

| Column | Type | Nullable | Default |
|---|---|---|---|
| provider | character varying (varchar) | NO |  |
| external_id | character varying (varchar) | NO |  |
| place_id | uuid (uuid) | NO |  |
| public_place_id | character varying (varchar) | NO |  |
| name | character varying (varchar) | NO |  |
| region_code | character varying (varchar) | NO |  |
| location | USER-DEFINED (geography) | NO |  |
| provenance | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_external_places_external_id_ck` (c): `CHECK (btrim(external_id::text) <> ''::text)`
- `catalog_external_places_name_ck` (c): `CHECK (btrim(name::text) <> ''::text)`
- `catalog_external_places_pkey` (p): `PRIMARY KEY (provider, external_id)`
- `catalog_external_places_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_external_places_place_id_key` (u): `UNIQUE (place_id)`
- `catalog_external_places_provenance_ck` (c): `CHECK (provenance::text = 'CLIENT_ASSERTED'::text)`
- `catalog_external_places_provider_ck` (c): `CHECK (provider::text = 'KAKAO'::text)`
- `catalog_external_places_public_place_ck` (c): `CHECK (public_place_id::text ~ '^p-ext-[a-f0-9]{32}$'::text)`
- `catalog_external_places_public_place_id_fkey` (f): `FOREIGN KEY (public_place_id) REFERENCES onmaru.catalog_place_public_ids(public_id)`
- `catalog_external_places_public_place_id_key` (u): `UNIQUE (public_place_id)`
- `catalog_external_places_region_code_ck` (c): `CHECK (region_code::text = 'kr-unassigned'::text OR region_code::text ~ '^kr-[a-z0-9]+(?:-[a-z0-9]+)*$'::text)`
- Index `catalog_external_places_location_gix`: `CREATE INDEX catalog_external_places_location_gix ON onmaru.catalog_external_places USING gist (location)`
- Index `catalog_external_places_pkey`: `CREATE UNIQUE INDEX catalog_external_places_pkey ON onmaru.catalog_external_places USING btree (provider, external_id)`
- Index `catalog_external_places_place_id_key`: `CREATE UNIQUE INDEX catalog_external_places_place_id_key ON onmaru.catalog_external_places USING btree (place_id)`
- Index `catalog_external_places_public_place_id_key`: `CREATE UNIQUE INDEX catalog_external_places_public_place_id_key ON onmaru.catalog_external_places USING btree (public_place_id)`

## onmaru.catalog_hanok_detail_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| type | character varying (varchar) | YES |  |
| hours | text (text) | YES |  |
| parking | text (text) | YES |  |
| homepage | text (text) | YES |  |
| source_ref_id | uuid (uuid) | NO |  |

- `catalog_hanok_detail_versions_pkey` (p): `PRIMARY KEY (revision_id, place_id)`
- `catalog_hanok_detail_versions_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_hanok_detail_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_hanok_detail_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_hanok_detail_versions_pkey`: `CREATE UNIQUE INDEX catalog_hanok_detail_versions_pkey ON onmaru.catalog_hanok_detail_versions USING btree (revision_id, place_id)`

## onmaru.catalog_kto_korean_content_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| source_ref_id | uuid (uuid) | NO |  |
| contentid | character varying (varchar) | NO |  |
| contenttypeid | character varying (varchar) | YES |  |
| title | character varying (varchar) | NO |  |
| addr1 | text (text) | YES |  |
| addr2 | text (text) | YES |  |
| zipcode | character varying (varchar) | YES |  |
| areacode | character varying (varchar) | YES |  |
| sigungucode | character varying (varchar) | YES |  |
| cat1 | character varying (varchar) | YES |  |
| cat2 | character varying (varchar) | YES |  |
| cat3 | character varying (varchar) | YES |  |
| lcls_systm1 | character varying (varchar) | YES |  |
| lcls_systm2 | character varying (varchar) | YES |  |
| lcls_systm3 | character varying (varchar) | YES |  |
| firstimage | text (text) | YES |  |
| firstimage2 | text (text) | YES |  |
| cpyrht_div_cd | character varying (varchar) | YES |  |
| mapx | numeric (numeric) | YES |  |
| mapy | numeric (numeric) | YES |  |
| mlevel | character varying (varchar) | YES |  |
| tel | character varying (varchar) | YES |  |
| createdtime | character varying (varchar) | YES |  |
| modifiedtime | character varying (varchar) | YES |  |
| showflag | character varying (varchar) | YES |  |
| raw_hash | character varying (varchar) | NO |  |
| ldong_regn_cd | character varying (varchar) | YES |  |
| ldong_signgu_cd | character varying (varchar) | YES |  |

- `catalog_kto_korean_content_versions_pkey` (p): `PRIMARY KEY (revision_id, source_ref_id)`
- `catalog_kto_korean_content_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_kto_korean_content_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_kto_korean_content_versions_area_idx`: `CREATE INDEX catalog_kto_korean_content_versions_area_idx ON onmaru.catalog_kto_korean_content_versions USING btree (areacode, sigungucode)`
- Index `catalog_kto_korean_content_versions_category_idx`: `CREATE INDEX catalog_kto_korean_content_versions_category_idx ON onmaru.catalog_kto_korean_content_versions USING btree (cat1, cat2, cat3)`
- Index `catalog_kto_korean_content_versions_contentid_idx`: `CREATE INDEX catalog_kto_korean_content_versions_contentid_idx ON onmaru.catalog_kto_korean_content_versions USING btree (contentid)`
- Index `catalog_kto_korean_content_versions_ldong_idx`: `CREATE INDEX catalog_kto_korean_content_versions_ldong_idx ON onmaru.catalog_kto_korean_content_versions USING btree (ldong_regn_cd, ldong_signgu_cd)`
- Index `catalog_kto_korean_content_versions_pkey`: `CREATE UNIQUE INDEX catalog_kto_korean_content_versions_pkey ON onmaru.catalog_kto_korean_content_versions USING btree (revision_id, source_ref_id)`

## onmaru.catalog_kto_korean_info_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| source_ref_id | uuid (uuid) | NO |  |
| serialnum | character varying (varchar) | NO |  |
| infoname | character varying (varchar) | YES |  |
| infotext | text (text) | YES |  |
| fldgubun | character varying (varchar) | YES |  |
| raw_hash | character varying (varchar) | NO |  |

- `catalog_kto_korean_info_versions_pkey` (p): `PRIMARY KEY (revision_id, source_ref_id, serialnum)`
- `catalog_kto_korean_info_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_kto_korean_info_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_kto_korean_info_versions_pkey`: `CREATE UNIQUE INDEX catalog_kto_korean_info_versions_pkey ON onmaru.catalog_kto_korean_info_versions USING btree (revision_id, source_ref_id, serialnum)`

## onmaru.catalog_kto_korean_intro_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| source_ref_id | uuid (uuid) | NO |  |
| heritage1 | character varying (varchar) | YES |  |
| heritage2 | character varying (varchar) | YES |  |
| heritage3 | character varying (varchar) | YES |  |
| infocenter | text (text) | YES |  |
| opendate | text (text) | YES |  |
| restdate | text (text) | YES |  |
| expguide | text (text) | YES |  |
| expagerange | text (text) | YES |  |
| accomcount | text (text) | YES |  |
| useseason | text (text) | YES |  |
| usetime | text (text) | YES |  |
| parking | text (text) | YES |  |
| chkbabycarriage | text (text) | YES |  |
| chkpet | text (text) | YES |  |
| chkcreditcard | text (text) | YES |  |
| raw_hash | character varying (varchar) | NO |  |

- `catalog_kto_korean_intro_versions_pkey` (p): `PRIMARY KEY (revision_id, source_ref_id)`
- `catalog_kto_korean_intro_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_kto_korean_intro_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_kto_korean_intro_versions_pkey`: `CREATE UNIQUE INDEX catalog_kto_korean_intro_versions_pkey ON onmaru.catalog_kto_korean_intro_versions USING btree (revision_id, source_ref_id)`

## onmaru.catalog_place_content_tag_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| position | integer (int4) | NO |  |
| label | character varying (varchar) | NO |  |
| score | numeric (numeric) | NO |  |
| source | USER-DEFINED (content_tag_source) | NO |  |
| algorithm_version | character varying (varchar) | NO |  |
| source_hash | character varying (varchar) | NO |  |
| generated_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_place_content_tag_versions_algorithm_version_ck` (c): `CHECK (btrim(algorithm_version::text) <> ''::text)`
- `catalog_place_content_tag_versions_label_ck` (c): `CHECK (btrim(label::text) <> ''::text)`
- `catalog_place_content_tag_versions_pkey` (p): `PRIMARY KEY (revision_id, place_id, "position")`
- `catalog_place_content_tag_versions_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_place_content_tag_versions_place_version_fkey` (f): `FOREIGN KEY (revision_id, place_id) REFERENCES onmaru.catalog_place_versions(revision_id, place_id)`
- `catalog_place_content_tag_versions_position_ck` (c): `CHECK ("position" >= 0 AND "position" < 7)`
- `catalog_place_content_tag_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_place_content_tag_versions_score_ck` (c): `CHECK (score >= 0::numeric)`
- `catalog_place_content_tag_versions_source_hash_ck` (c): `CHECK (btrim(source_hash::text) <> ''::text)`
- Index `catalog_place_content_tag_versions_label_uq`: `CREATE UNIQUE INDEX catalog_place_content_tag_versions_label_uq ON onmaru.catalog_place_content_tag_versions USING btree (revision_id, place_id, lower((label)::text))`
- Index `catalog_place_content_tag_versions_lookup_idx`: `CREATE INDEX catalog_place_content_tag_versions_lookup_idx ON onmaru.catalog_place_content_tag_versions USING btree (label, revision_id)`
- Index `catalog_place_content_tag_versions_pkey`: `CREATE UNIQUE INDEX catalog_place_content_tag_versions_pkey ON onmaru.catalog_place_content_tag_versions USING btree (revision_id, place_id, "position")`

## onmaru.catalog_place_identity

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_place_identity_pkey` (p): `PRIMARY KEY (id)`
- Index `catalog_place_identity_pkey`: `CREATE UNIQUE INDEX catalog_place_identity_pkey ON onmaru.catalog_place_identity USING btree (id)`

## onmaru.catalog_place_image_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| position | integer (int4) | NO |  |
| origin_img_url | text (text) | NO |  |
| small_image_url | text (text) | YES |  |
| image_name | character varying (varchar) | YES |  |
| source_ref_id | uuid (uuid) | NO |  |
| rights_note | text (text) | YES |  |

- `catalog_place_image_versions_pkey` (p): `PRIMARY KEY (revision_id, place_id, "position")`
- `catalog_place_image_versions_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_place_image_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_place_image_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_place_image_versions_pkey`: `CREATE UNIQUE INDEX catalog_place_image_versions_pkey ON onmaru.catalog_place_image_versions USING btree (revision_id, place_id, "position")`
- Index `catalog_place_image_versions_source_ref_id_idx`: `CREATE INDEX catalog_place_image_versions_source_ref_id_idx ON onmaru.catalog_place_image_versions USING btree (source_ref_id)`

## onmaru.catalog_place_public_ids

| Column | Type | Nullable | Default |
|---|---|---|---|
| public_id | character varying (varchar) | NO |  |
| place_id | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `catalog_place_public_ids_format_ck` (c): `CHECK (public_id::text ~ '^p-[a-z0-9]+(-[a-z0-9]+)*$'::text)`
- `catalog_place_public_ids_pkey` (p): `PRIMARY KEY (public_id)`
- `catalog_place_public_ids_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_place_public_ids_place_id_key` (u): `UNIQUE (place_id)`
- Index `catalog_place_public_ids_pkey`: `CREATE UNIQUE INDEX catalog_place_public_ids_pkey ON onmaru.catalog_place_public_ids USING btree (public_id)`
- Index `catalog_place_public_ids_place_id_key`: `CREATE UNIQUE INDEX catalog_place_public_ids_place_id_key ON onmaru.catalog_place_public_ids USING btree (place_id)`

## onmaru.catalog_place_sources

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| provider | character varying (varchar) | NO |  |
| dataset | character varying (varchar) | NO |  |
| external_id | character varying (varchar) | NO |  |
| language | character varying (varchar) | NO |  |
| fetched_at | timestamp with time zone (timestamptz) | NO |  |
| payload_hash | character varying (varchar) | YES |  |

- `catalog_place_sources_pkey` (p): `PRIMARY KEY (id)`
- `catalog_place_sources_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_place_sources_provider_dataset_external_id_language_uq` (u): `UNIQUE (provider, dataset, external_id, language)`
- Index `catalog_place_sources_pkey`: `CREATE UNIQUE INDEX catalog_place_sources_pkey ON onmaru.catalog_place_sources USING btree (id)`
- Index `catalog_place_sources_place_id_idx`: `CREATE INDEX catalog_place_sources_place_id_idx ON onmaru.catalog_place_sources USING btree (place_id)`
- Index `catalog_place_sources_provider_dataset_external_id_language_uq`: `CREATE UNIQUE INDEX catalog_place_sources_provider_dataset_external_id_language_uq ON onmaru.catalog_place_sources USING btree (provider, dataset, external_id, language)`

## onmaru.catalog_place_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| source_ref_id | uuid (uuid) | NO |  |
| region_id | uuid (uuid) | YES |  |
| name | character varying (varchar) | NO |  |
| category | character varying (varchar) | NO |  |
| address | text (text) | YES |  |
| location | USER-DEFINED (geography) | YES |  |
| overview | text (text) | YES |  |
| visit_review_eligible | boolean (bool) | NO |  |
| status | USER-DEFINED (catalog_place_status) | NO |  |
| normalized_hash | character varying (varchar) | NO |  |

- `catalog_place_versions_pkey` (p): `PRIMARY KEY (revision_id, place_id)`
- `catalog_place_versions_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `catalog_place_versions_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `catalog_place_versions_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `catalog_place_versions_source_ref_id_fkey` (f): `FOREIGN KEY (source_ref_id) REFERENCES onmaru.catalog_place_sources(id)`
- Index `catalog_place_versions_location_gix`: `CREATE INDEX catalog_place_versions_location_gix ON onmaru.catalog_place_versions USING gist (location)`
- Index `catalog_place_versions_pkey`: `CREATE UNIQUE INDEX catalog_place_versions_pkey ON onmaru.catalog_place_versions USING btree (revision_id, place_id)`
- Index `catalog_place_versions_region_id_idx`: `CREATE INDEX catalog_place_versions_region_id_idx ON onmaru.catalog_place_versions USING btree (region_id)`
- Index `catalog_place_versions_status_category_idx`: `CREATE INDEX catalog_place_versions_status_category_idx ON onmaru.catalog_place_versions USING btree (status, category)`

## onmaru.catalog_region_boundaries

| Column | Type | Nullable | Default |
|---|---|---|---|
| boundary_revision | character varying (varchar) | NO |  |
| region_id | uuid (uuid) | NO |  |
| geometry | USER-DEFINED (geometry) | NO |  |
| source_name | character varying (varchar) | NO |  |
| rights_note | text (text) | NO |  |
| observed_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_region_boundaries_pkey` (p): `PRIMARY KEY (boundary_revision, region_id)`
- `catalog_region_boundaries_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- Index `catalog_region_boundaries_geometry_gix`: `CREATE INDEX catalog_region_boundaries_geometry_gix ON onmaru.catalog_region_boundaries USING gist (geometry)`
- Index `catalog_region_boundaries_pkey`: `CREATE UNIQUE INDEX catalog_region_boundaries_pkey ON onmaru.catalog_region_boundaries USING btree (boundary_revision, region_id)`

## onmaru.catalog_region_source_code_verifications

| Column | Type | Nullable | Default |
|---|---|---|---|
| provider | character varying (varchar) | NO |  |
| dataset | character varying (varchar) | NO |  |
| source_code | character varying (varchar) | NO |  |
| valid_from | date (date) | NO |  |
| official_source_url | text (text) | NO |  |
| verified_at | timestamp with time zone (timestamptz) | NO |  |
| verified_by | character varying (varchar) | NO |  |

- `catalog_datalab_verification_mapping_integrity` (t): `TRIGGER DEFERRABLE INITIALLY DEFERRED`
- `catalog_region_source_code_verifications_mapping_fk` (f): `FOREIGN KEY (provider, dataset, source_code, valid_from) REFERENCES onmaru.catalog_region_source_codes(provider, dataset, source_code, valid_from)`
- `catalog_region_source_code_verifications_official_url_ck` (c): `CHECK (official_source_url ~ '^https://[^[:space:]]+$'::text)`
- `catalog_region_source_code_verifications_pkey` (p): `PRIMARY KEY (provider, dataset, source_code, valid_from)`
- `catalog_region_source_code_verifications_verified_by_ck` (c): `CHECK (btrim(verified_by::text) <> ''::text)`
- Index `catalog_region_source_code_verifications_pkey`: `CREATE UNIQUE INDEX catalog_region_source_code_verifications_pkey ON onmaru.catalog_region_source_code_verifications USING btree (provider, dataset, source_code, valid_from)`

## onmaru.catalog_region_source_codes

| Column | Type | Nullable | Default |
|---|---|---|---|
| provider | character varying (varchar) | NO |  |
| dataset | character varying (varchar) | NO |  |
| source_code | character varying (varchar) | NO |  |
| valid_from | date (date) | NO |  |
| region_id | uuid (uuid) | NO |  |
| valid_to | date (date) | YES |  |

- `catalog_datalab_source_mapping_integrity` (t): `TRIGGER DEFERRABLE INITIALLY DEFERRED`
- `catalog_region_source_codes_pkey` (p): `PRIMARY KEY (provider, dataset, source_code, valid_from)`
- `catalog_region_source_codes_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- Index `catalog_region_source_codes_pkey`: `CREATE UNIQUE INDEX catalog_region_source_codes_pkey ON onmaru.catalog_region_source_codes USING btree (provider, dataset, source_code, valid_from)`
- Index `catalog_region_source_codes_region_id_idx`: `CREATE INDEX catalog_region_source_codes_region_id_idx ON onmaru.catalog_region_source_codes USING btree (region_id)`

## onmaru.catalog_regions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| parent_id | uuid (uuid) | YES |  |
| code | character varying (varchar) | NO |  |
| name | character varying (varchar) | NO |  |
| level | USER-DEFINED (catalog_region_level) | NO |  |
| active | boolean (bool) | NO |  |

- `catalog_regions_code_key` (u): `UNIQUE (code)`
- `catalog_regions_parent_id_fkey` (f): `FOREIGN KEY (parent_id) REFERENCES onmaru.catalog_regions(id)`
- `catalog_regions_pkey` (p): `PRIMARY KEY (id)`
- Index `catalog_regions_code_key`: `CREATE UNIQUE INDEX catalog_regions_code_key ON onmaru.catalog_regions USING btree (code)`
- Index `catalog_regions_pkey`: `CREATE UNIQUE INDEX catalog_regions_pkey ON onmaru.catalog_regions USING btree (id)`

## onmaru.catalog_screen_hanok_placements

| Column | Type | Nullable | Default |
|---|---|---|---|
| place_id | character varying (varchar) | NO |  |
| media_type | character varying (varchar) | NO |  |
| work_title | character varying (varchar) | NO |  |
| subtitle | text (text) | YES |  |
| tags | jsonb (jsonb) | NO | '[]'::jsonb |
| source_url | text (text) | NO |  |
| source_title | text (text) | YES |  |
| published_at | timestamp with time zone (timestamptz) | NO |  |

- `catalog_screen_hanok_placements_media_type_ck` (c): `CHECK (media_type::text = ANY (ARRAY['K_DRAMA'::character varying, 'CINEMA'::character varying, 'KPOP'::character varying]::text[]))`
- `catalog_screen_hanok_placements_pkey` (p): `PRIMARY KEY (place_id, media_type, work_title)`
- `catalog_screen_hanok_placements_source_url_ck` (c): `CHECK (btrim(source_url) <> ''::text)`
- `catalog_screen_hanok_placements_tags_array_ck` (c): `CHECK (jsonb_typeof(tags) = 'array'::text)`
- Index `catalog_screen_hanok_placements_pkey`: `CREATE UNIQUE INDEX catalog_screen_hanok_placements_pkey ON onmaru.catalog_screen_hanok_placements USING btree (place_id, media_type, work_title)`
- Index `catalog_screen_hanok_placements_published_at_idx`: `CREATE INDEX catalog_screen_hanok_placements_published_at_idx ON onmaru.catalog_screen_hanok_placements USING btree (published_at DESC, place_id)`

## onmaru.community_review_likes

| Column | Type | Nullable | Default |
|---|---|---|---|
| review_id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `community_review_likes_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `community_review_likes_pkey` (p): `PRIMARY KEY (review_id, member_id)`
- `community_review_likes_review_id_fkey` (f): `FOREIGN KEY (review_id) REFERENCES onmaru.community_visit_reviews(id)`
- Index `community_review_likes_member_id_idx`: `CREATE INDEX community_review_likes_member_id_idx ON onmaru.community_review_likes USING btree (member_id)`
- Index `community_review_likes_pkey`: `CREATE UNIQUE INDEX community_review_likes_pkey ON onmaru.community_review_likes USING btree (review_id, member_id)`

## onmaru.community_review_moderation_actions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| review_id | uuid (uuid) | NO |  |
| actor_type | character varying (varchar) | NO |  |
| actor_ref | character varying (varchar) | YES |  |
| previous_status | USER-DEFINED (community_review_status) | NO |  |
| next_status | USER-DEFINED (community_review_status) | NO |  |
| reason | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `community_review_moderation_actions_actor_type_ck` (c): `CHECK (actor_type::text = ANY (ARRAY['SYSTEM'::character varying, 'OPERATOR'::character varying]::text[]))`
- `community_review_moderation_actions_pkey` (p): `PRIMARY KEY (id)`
- `community_review_moderation_actions_reason_ck` (c): `CHECK (btrim(reason::text) <> ''::text)`
- `community_review_moderation_actions_review_id_fkey` (f): `FOREIGN KEY (review_id) REFERENCES onmaru.community_visit_reviews(id)`
- `community_review_moderation_actions_status_change_ck` (c): `CHECK (previous_status <> next_status)`
- Index `community_review_moderation_actions_pkey`: `CREATE UNIQUE INDEX community_review_moderation_actions_pkey ON onmaru.community_review_moderation_actions USING btree (id)`
- Index `community_review_moderation_actions_review_created_at_idx`: `CREATE INDEX community_review_moderation_actions_review_created_at_idx ON onmaru.community_review_moderation_actions USING btree (review_id, created_at)`

## onmaru.community_review_reports

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| review_id | uuid (uuid) | NO |  |
| reporter_member_id | uuid (uuid) | NO |  |
| reason | character varying (varchar) | NO |  |
| detail | text (text) | YES |  |
| status | USER-DEFINED (community_report_status) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| resolved_at | timestamp with time zone (timestamptz) | YES |  |

- `community_review_reports_pkey` (p): `PRIMARY KEY (id)`
- `community_review_reports_reason_ck` (c): `CHECK (reason::text = ANY (ARRAY['SPAM'::character varying, 'ABUSE'::character varying, 'PERSONAL_DATA'::character varying, 'COPYRIGHT'::character varying, 'OTHER'::character varying]::text[]))`
- `community_review_reports_reporter_member_id_fkey` (f): `FOREIGN KEY (reporter_member_id) REFERENCES onmaru.identity_members(id)`
- `community_review_reports_resolved_at_ck` (c): `CHECK (status = 'OPEN'::onmaru.community_report_status AND resolved_at IS NULL OR (status = ANY (ARRAY['RESOLVED'::onmaru.community_report_status, 'DISMISSED'::onmaru.community_report_status])) AND resolved_at IS NOT NULL)`
- `community_review_reports_review_id_fkey` (f): `FOREIGN KEY (review_id) REFERENCES onmaru.community_visit_reviews(id)`
- Index `community_review_reports_admin_open_reason_page_idx`: `CREATE INDEX community_review_reports_admin_open_reason_page_idx ON onmaru.community_review_reports USING btree (reason, created_at DESC, id DESC) WHERE (status = 'OPEN'::onmaru.community_report_status)`
- Index `community_review_reports_open_uq`: `CREATE UNIQUE INDEX community_review_reports_open_uq ON onmaru.community_review_reports USING btree (review_id, reporter_member_id) WHERE (status = 'OPEN'::onmaru.community_report_status)`
- Index `community_review_reports_pkey`: `CREATE UNIQUE INDEX community_review_reports_pkey ON onmaru.community_review_reports USING btree (id)`
- Index `community_review_reports_status_created_at_idx`: `CREATE INDEX community_review_reports_status_created_at_idx ON onmaru.community_review_reports USING btree (status, created_at)`

## onmaru.community_visit_reviews

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| text | text (text) | NO |  |
| status | USER-DEFINED (community_review_status) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| deleted_at | timestamp with time zone (timestamptz) | YES |  |
| mood | character varying (varchar) | YES |  |
| score | smallint (int2) | YES |  |
| tags | jsonb (jsonb) | NO | '[]'::jsonb |
| public_place_id | character varying (varchar) | YES |  |
| place_name | character varying (varchar) | YES |  |
| region_code | character varying (varchar) | YES |  |
| latitude | numeric (numeric) | YES |  |
| longitude | numeric (numeric) | YES |  |

- `community_visit_reviews_deleted_at_ck` (c): `CHECK (status <> 'DELETED'::onmaru.community_review_status OR deleted_at IS NOT NULL)`
- `community_visit_reviews_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `community_visit_reviews_mood_ck` (c): `CHECK (mood IS NULL OR (mood::text = ANY (ARRAY['북적'::character varying, '한적'::character varying]::text[])))`
- `community_visit_reviews_pkey` (p): `PRIMARY KEY (id)`
- `community_visit_reviews_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `community_visit_reviews_public_place_id_fkey` (f): `FOREIGN KEY (public_place_id) REFERENCES onmaru.catalog_place_public_ids(public_id)`
- `community_visit_reviews_public_place_id_format_ck` (c): `CHECK (public_place_id IS NULL OR public_place_id::text ~ '^p-[a-z0-9]+(-[a-z0-9]+)*$'::text)`
- `community_visit_reviews_score_ck` (c): `CHECK (score IS NULL OR score >= 1 AND score <= 5)`
- `community_visit_reviews_tags_array_ck` (c): `CHECK (jsonb_typeof(tags) = 'array'::text)`
- `community_visit_reviews_text_ck` (c): `CHECK (btrim(text) <> ''::text)`
- Index `community_visit_reviews_admin_status_page_idx`: `CREATE INDEX community_visit_reviews_admin_status_page_idx ON onmaru.community_visit_reviews USING btree (status, created_at DESC, id DESC) WHERE ((public_place_id IS NOT NULL) AND (latitude IS NOT NULL) AND (longitude IS NOT NULL))`
- Index `community_visit_reviews_created_at_idx`: `CREATE INDEX community_visit_reviews_created_at_idx ON onmaru.community_visit_reviews USING btree (created_at, id)`
- Index `community_visit_reviews_member_id_idx`: `CREATE INDEX community_visit_reviews_member_id_idx ON onmaru.community_visit_reviews USING btree (member_id)`
- Index `community_visit_reviews_pkey`: `CREATE UNIQUE INDEX community_visit_reviews_pkey ON onmaru.community_visit_reviews USING btree (id)`
- Index `community_visit_reviews_place_created_at_idx`: `CREATE INDEX community_visit_reviews_place_created_at_idx ON onmaru.community_visit_reviews USING btree (place_id, created_at, id)`
- Index `community_visit_reviews_public_place_created_at_idx`: `CREATE INDEX community_visit_reviews_public_place_created_at_idx ON onmaru.community_visit_reviews USING btree (public_place_id, created_at, id)`

## onmaru.content_tag_overrides

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| target_type | USER-DEFINED (content_tag_override_target) | NO |  |
| target_id | uuid (uuid) | NO |  |
| label | character varying (varchar) | NO |  |
| action | USER-DEFINED (content_tag_override_action) | NO |  |
| reason | text (text) | YES |  |
| created_by | uuid (uuid) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | YES |  |

- `content_tag_overrides_created_by_fkey` (f): `FOREIGN KEY (created_by) REFERENCES onmaru.identity_members(id)`
- `content_tag_overrides_expires_at_ck` (c): `CHECK (expires_at IS NULL OR expires_at > created_at)`
- `content_tag_overrides_label_ck` (c): `CHECK (btrim(label::text) <> ''::text)`
- `content_tag_overrides_pkey` (p): `PRIMARY KEY (id)`
- Index `content_tag_overrides_pkey`: `CREATE UNIQUE INDEX content_tag_overrides_pkey ON onmaru.content_tag_overrides USING btree (id)`
- Index `content_tag_overrides_target_idx`: `CREATE INDEX content_tag_overrides_target_idx ON onmaru.content_tag_overrides USING btree (target_type, target_id)`
- Index `content_tag_overrides_target_label_action_uq`: `CREATE UNIQUE INDEX content_tag_overrides_target_label_action_uq ON onmaru.content_tag_overrides USING btree (target_type, target_id, lower((label)::text), action)`

## onmaru.diary_art

| Column | Type | Nullable | Default |
|---|---|---|---|
| job_id | uuid (uuid) | NO |  |
| page | smallint (int2) | NO |  |
| mime | text (text) | NO |  |
| content | bytea (bytea) | NO |  |

- `diary_art_content_check` (c): `CHECK (octet_length(content) >= 1 AND octet_length(content) <= 3145728)`
- `diary_art_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.diary_jobs(id) ON DELETE CASCADE`
- `diary_art_mime_check` (c): `CHECK (mime = ANY (ARRAY['image/png'::text, 'image/jpeg'::text]))`
- `diary_art_page_check` (c): `CHECK (page >= 1 AND page <= 4)`
- `diary_art_pkey` (p): `PRIMARY KEY (job_id, page)`
- Index `diary_art_pkey`: `CREATE UNIQUE INDEX diary_art_pkey ON onmaru.diary_art USING btree (job_id, page)`

## onmaru.diary_jobs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| owner_id | uuid (uuid) | NO |  |
| month_kst | date (date) | NO |  |
| op_id | uuid (uuid) | NO |  |
| request_fingerprint | bytea (bytea) | NO |  |
| export_id | uuid (uuid) | NO |  |
| version | bigint (int8) | NO |  |
| state | text (text) | NO |  |
| generation | integer (int4) | NO | 1 |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| result | jsonb (jsonb) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `diary_jobs_check` (c): `CHECK ((state = 'SUCCEEDED'::text) = (result IS NOT NULL))`
- `diary_jobs_export_id_version_fkey` (f): `FOREIGN KEY (export_id, version) REFERENCES onmaru.trip_export_versions(export_id, version) ON DELETE CASCADE`
- `diary_jobs_generation_check` (c): `CHECK (generation > 0)`
- `diary_jobs_owner_id_export_id_fkey` (f): `FOREIGN KEY (owner_id, export_id) REFERENCES onmaru.trip_exports(owner_id, id) ON DELETE CASCADE`
- `diary_jobs_owner_id_month_kst_fkey` (f): `FOREIGN KEY (owner_id, month_kst) REFERENCES onmaru.diary_months(owner_id, month_kst) ON DELETE CASCADE`
- `diary_jobs_owner_id_op_id_key` (u): `UNIQUE (owner_id, op_id)`
- `diary_jobs_pkey` (p): `PRIMARY KEY (id)`
- `diary_jobs_result_check` (c): `CHECK (result IS NULL OR jsonb_typeof(result) = 'array'::text AND jsonb_array_length(result) = 4)`
- `diary_jobs_state_check` (c): `CHECK (state = ANY (ARRAY['QUEUED'::text, 'RUNNING'::text, 'SUCCEEDED'::text, 'FAILED'::text, 'EXPIRED'::text]))`
- Index `diary_jobs_owner_id_op_id_key`: `CREATE UNIQUE INDEX diary_jobs_owner_id_op_id_key ON onmaru.diary_jobs USING btree (owner_id, op_id)`
- Index `diary_jobs_pkey`: `CREATE UNIQUE INDEX diary_jobs_pkey ON onmaru.diary_jobs USING btree (id)`
- Index `diary_pending_idx`: `CREATE INDEX diary_pending_idx ON onmaru.diary_jobs USING btree (expires_at) WHERE (state = ANY (ARRAY['QUEUED'::text, 'RUNNING'::text]))`

## onmaru.diary_months

| Column | Type | Nullable | Default |
|---|---|---|---|
| owner_id | uuid (uuid) | NO |  |
| month_kst | date (date) | NO |  |
| reserved | integer (int4) | NO | 0 |
| used | integer (int4) | NO | 0 |

- `diary_months_check` (c): `CHECK ((used + reserved) <= 3)`
- `diary_months_month_kst_check` (c): `CHECK (EXTRACT(day FROM month_kst) = 1::numeric)`
- `diary_months_owner_id_fkey` (f): `FOREIGN KEY (owner_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `diary_months_pkey` (p): `PRIMARY KEY (owner_id, month_kst)`
- `diary_months_reserved_check` (c): `CHECK (reserved >= 0 AND reserved <= 3)`
- `diary_months_used_check` (c): `CHECK (used >= 0 AND used <= 3)`
- Index `diary_months_pkey`: `CREATE UNIQUE INDEX diary_months_pkey ON onmaru.diary_months USING btree (owner_id, month_kst)`

## onmaru.discovery_explorations

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| owner_member_id | uuid (uuid) | YES |  |
| owner_guest_id | uuid (uuid) | YES |  |
| state_version | integer (int4) | NO |  |
| board | jsonb (jsonb) | YES |  |
| pinned_refs | jsonb (jsonb) | NO |  |
| excluded_refs | jsonb (jsonb) | NO |  |
| region_id | uuid (uuid) | YES |  |
| expires_at | timestamp with time zone (timestamptz) | YES |  |
| deleted_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO |  |
| title | character varying (varchar) | YES |  |
| last_user_query_preview | character varying (varchar) | YES |  |
| need_state | jsonb (jsonb) | NO | '{}'::jsonb |
| shown_place_ids | jsonb (jsonb) | NO | '[]'::jsonb |

- `discovery_explorations_board_object_ck` (c): `CHECK (board IS NULL OR jsonb_typeof(board) = 'object'::text)`
- `discovery_explorations_excluded_refs_array_ck` (c): `CHECK (jsonb_typeof(excluded_refs) = 'array'::text)`
- `discovery_explorations_need_state_object_ck` (c): `CHECK (jsonb_typeof(need_state) = 'object'::text)`
- `discovery_explorations_owner_guest_id_fkey` (f): `FOREIGN KEY (owner_guest_id) REFERENCES onmaru.identity_guests(id)`
- `discovery_explorations_owner_member_id_fkey` (f): `FOREIGN KEY (owner_member_id) REFERENCES onmaru.identity_members(id)`
- `discovery_explorations_owner_xor_ck` (c): `CHECK ((owner_member_id IS NULL) <> (owner_guest_id IS NULL))`
- `discovery_explorations_pinned_refs_array_ck` (c): `CHECK (jsonb_typeof(pinned_refs) = 'array'::text)`
- `discovery_explorations_pkey` (p): `PRIMARY KEY (id)`
- `discovery_explorations_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `discovery_explorations_shown_place_ids_array_ck` (c): `CHECK (jsonb_typeof(shown_place_ids) = 'array'::text)`
- `discovery_explorations_state_version_ck` (c): `CHECK (state_version >= 0)`
- `discovery_explorations_updated_at_ck` (c): `CHECK (updated_at >= created_at)`
- Index `discovery_explorations_active_guest_idx`: `CREATE INDEX discovery_explorations_active_guest_idx ON onmaru.discovery_explorations USING btree (owner_guest_id, updated_at DESC, id DESC) WHERE (deleted_at IS NULL)`
- Index `discovery_explorations_active_member_idx`: `CREATE INDEX discovery_explorations_active_member_idx ON onmaru.discovery_explorations USING btree (owner_member_id, updated_at DESC, id DESC) WHERE (deleted_at IS NULL)`
- Index `discovery_explorations_expires_at_idx`: `CREATE INDEX discovery_explorations_expires_at_idx ON onmaru.discovery_explorations USING btree (expires_at) WHERE ((expires_at IS NOT NULL) AND (deleted_at IS NULL))`
- Index `discovery_explorations_owner_guest_updated_idx`: `CREATE INDEX discovery_explorations_owner_guest_updated_idx ON onmaru.discovery_explorations USING btree (owner_guest_id, updated_at)`
- Index `discovery_explorations_owner_member_updated_idx`: `CREATE INDEX discovery_explorations_owner_member_updated_idx ON onmaru.discovery_explorations USING btree (owner_member_id, updated_at)`
- Index `discovery_explorations_pkey`: `CREATE UNIQUE INDEX discovery_explorations_pkey ON onmaru.discovery_explorations USING btree (id)`

## onmaru.discovery_proposals

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| run_id | uuid (uuid) | NO |  |
| exploration_id | uuid (uuid) | NO |  |
| base_version | integer (int4) | NO |  |
| ordered_refs | jsonb (jsonb) | NO |  |
| reasons | jsonb (jsonb) | NO |  |
| evidence | jsonb (jsonb) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| status | USER-DEFINED (discovery_proposal_status) | NO |  |

- `discovery_proposals_base_version_ck` (c): `CHECK (base_version >= 0)`
- `discovery_proposals_evidence_object_ck` (c): `CHECK (jsonb_typeof(evidence) = 'object'::text)`
- `discovery_proposals_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `discovery_proposals_ordered_refs_array_ck` (c): `CHECK (jsonb_typeof(ordered_refs) = 'array'::text)`
- `discovery_proposals_pkey` (p): `PRIMARY KEY (id)`
- `discovery_proposals_reasons_object_ck` (c): `CHECK (jsonb_typeof(reasons) = 'object'::text)`
- `discovery_proposals_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id)`
- `discovery_proposals_run_id_key` (u): `UNIQUE (run_id)`
- Index `discovery_proposals_exploration_status_idx`: `CREATE INDEX discovery_proposals_exploration_status_idx ON onmaru.discovery_proposals USING btree (exploration_id, status)`
- Index `discovery_proposals_pkey`: `CREATE UNIQUE INDEX discovery_proposals_pkey ON onmaru.discovery_proposals USING btree (id)`
- Index `discovery_proposals_retention_expired_idx`: `CREATE INDEX discovery_proposals_retention_expired_idx ON onmaru.discovery_proposals USING btree (expires_at, id)`
- Index `discovery_proposals_run_id_key`: `CREATE UNIQUE INDEX discovery_proposals_run_id_key ON onmaru.discovery_proposals USING btree (run_id)`

## onmaru.discovery_run_commands

| Column | Type | Nullable | Default |
|---|---|---|---|
| actor_key | character varying (varchar) | NO |  |
| operation | character varying (varchar) | NO |  |
| command_key | uuid (uuid) | NO |  |
| request_hash | character varying (varchar) | NO |  |
| run_id | uuid (uuid) | NO |  |
| result_status | USER-DEFINED (discovery_run_status) | NO |  |
| result_stage | character varying (varchar) | YES |  |
| result_outcome | character varying (varchar) | YES |  |
| result_generation | integer (int4) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |

- `discovery_run_commands_actor_key_ck` (c): `CHECK (btrim(actor_key::text) <> ''::text)`
- `discovery_run_commands_expiry_ck` (c): `CHECK (expires_at > created_at)`
- `discovery_run_commands_generation_ck` (c): `CHECK (result_generation > 0)`
- `discovery_run_commands_operation_ck` (c): `CHECK (operation::text = ANY (ARRAY['CREATE'::character varying, 'CLAIM'::character varying, 'ADVANCE_STAGE'::character varying, 'FINISH'::character varying, 'CANCEL'::character varying]::text[]))`
- `discovery_run_commands_pkey` (p): `PRIMARY KEY (actor_key, operation, command_key)`
- `discovery_run_commands_request_hash_ck` (c): `CHECK (btrim(request_hash::text) <> ''::text)`
- `discovery_run_commands_result_stage_ck` (c): `CHECK (result_stage IS NULL OR (result_stage::text = ANY (ARRAY['INTERPRETING'::character varying, 'RETRIEVING'::character varying, 'SELECTING_EVIDENCE'::character varying, 'GENERATING'::character varying, 'VALIDATING'::character varying, 'PERSISTING'::character varying]::text[])))`
- `discovery_run_commands_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id)`
- Index `discovery_run_commands_expires_at_idx`: `CREATE INDEX discovery_run_commands_expires_at_idx ON onmaru.discovery_run_commands USING btree (expires_at)`
- Index `discovery_run_commands_pkey`: `CREATE UNIQUE INDEX discovery_run_commands_pkey ON onmaru.discovery_run_commands USING btree (actor_key, operation, command_key)`

## onmaru.discovery_run_observations

| Column | Type | Nullable | Default |
|---|---|---|---|
| run_id | uuid (uuid) | NO |  |
| trace_id | character varying (varchar) | YES |  |
| observation_status | character varying (varchar) | NO |  |
| trace_coverage | character varying (varchar) | NO |  |
| route | character varying (varchar) | NO |  |
| outcome | character varying (varchar) | NO |  |
| corpus_revision | character varying (varchar) | YES |  |
| config_hash | character varying (varchar) | YES |  |
| prompt_version | character varying (varchar) | YES |  |
| stages | jsonb (jsonb) | NO | '[]'::jsonb |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |
| updated_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `discovery_run_observations_pkey` (p): `PRIMARY KEY (run_id)`
- `discovery_run_observations_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id) ON DELETE CASCADE`
- `discovery_run_observations_stages_array_ck` (c): `CHECK (jsonb_typeof(stages) = 'array'::text)`
- Index `discovery_run_observations_pkey`: `CREATE UNIQUE INDEX discovery_run_observations_pkey ON onmaru.discovery_run_observations USING btree (run_id)`
- Index `discovery_run_observations_trace_id_idx`: `CREATE INDEX discovery_run_observations_trace_id_idx ON onmaru.discovery_run_observations USING btree (trace_id) WHERE (trace_id IS NOT NULL)`

## onmaru.discovery_runs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| exploration_id | uuid (uuid) | NO |  |
| actor_key | character varying (varchar) | NO |  |
| base_version | integer (int4) | NO |  |
| status | USER-DEFINED (discovery_run_status) | NO |  |
| stage | character varying (varchar) | YES |  |
| outcome | character varying (varchar) | YES |  |
| clarification | jsonb (jsonb) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| deadline_at | timestamp with time zone (timestamptz) | NO |  |
| started_at | timestamp with time zone (timestamptz) | YES |  |
| generation | integer (int4) | NO |  |
| error_code | character varying (varchar) | YES |  |
| engine | character varying (varchar) | NO |  |
| lease_expires_at | timestamp with time zone (timestamptz) | YES |  |
| degraded_reason | character varying (varchar) | YES |  |
| retry_after_ms | bigint (int8) | NO | 0 |
| loop_round | integer (int4) | NO | 0 |

- `discovery_runs_actor_key_ck` (c): `CHECK (btrim(actor_key::text) <> ''::text)`
- `discovery_runs_base_version_ck` (c): `CHECK (base_version >= 0)`
- `discovery_runs_clarification_object_ck` (c): `CHECK (clarification IS NULL OR jsonb_typeof(clarification) = 'object'::text)`
- `discovery_runs_deadline_ck` (c): `CHECK (deadline_at > created_at)`
- `discovery_runs_engine_ck` (c): `CHECK (btrim(engine::text) <> ''::text)`
- `discovery_runs_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `discovery_runs_generation_ck` (c): `CHECK (generation > 0)`
- `discovery_runs_pkey` (p): `PRIMARY KEY (id)`
- `discovery_runs_retry_after_ms_ck` (c): `CHECK (retry_after_ms >= 0)`
- `discovery_runs_stage_ck` (c): `CHECK (stage IS NULL OR (stage::text = ANY (ARRAY['INTERPRETING'::character varying, 'RETRIEVING'::character varying, 'SELECTING_EVIDENCE'::character varying, 'GENERATING'::character varying, 'VALIDATING'::character varying, 'PERSISTING'::character varying]::text[])))`
- `discovery_runs_status_outcome_ck` (c): `CHECK ((status = ANY (ARRAY['QUEUED'::onmaru.discovery_run_status, 'RUNNING'::onmaru.discovery_run_status])) AND outcome IS NULL OR status = 'COMPLETED'::onmaru.discovery_run_status AND outcome IS NOT NULL OR (status = ANY (ARRAY['FAILED'::onmaru.discovery_run_status, 'CANCELLED'::onmaru.discovery_run_status])) AND outcome IS NULL)`
- Index `discovery_runs_active_actor_uq`: `CREATE UNIQUE INDEX discovery_runs_active_actor_uq ON onmaru.discovery_runs USING btree (actor_key) WHERE (status = ANY (ARRAY['QUEUED'::onmaru.discovery_run_status, 'RUNNING'::onmaru.discovery_run_status]))`
- Index `discovery_runs_active_exploration_uq`: `CREATE UNIQUE INDEX discovery_runs_active_exploration_uq ON onmaru.discovery_runs USING btree (exploration_id) WHERE (status = ANY (ARRAY['QUEUED'::onmaru.discovery_run_status, 'RUNNING'::onmaru.discovery_run_status]))`
- Index `discovery_runs_active_lease_expires_at_idx`: `CREATE INDEX discovery_runs_active_lease_expires_at_idx ON onmaru.discovery_runs USING btree (lease_expires_at) WHERE (status = 'RUNNING'::onmaru.discovery_run_status)`
- Index `discovery_runs_actor_key_idx`: `CREATE INDEX discovery_runs_actor_key_idx ON onmaru.discovery_runs USING btree (actor_key)`
- Index `discovery_runs_deadline_at_idx`: `CREATE INDEX discovery_runs_deadline_at_idx ON onmaru.discovery_runs USING btree (deadline_at)`
- Index `discovery_runs_exploration_id_idx`: `CREATE INDEX discovery_runs_exploration_id_idx ON onmaru.discovery_runs USING btree (exploration_id)`
- Index `discovery_runs_pkey`: `CREATE UNIQUE INDEX discovery_runs_pkey ON onmaru.discovery_runs USING btree (id)`
- Index `discovery_runs_retention_terminal_idx`: `CREATE INDEX discovery_runs_retention_terminal_idx ON onmaru.discovery_runs USING btree (deadline_at, id) WHERE (status = ANY (ARRAY['COMPLETED'::onmaru.discovery_run_status, 'FAILED'::onmaru.discovery_run_status, 'CANCELLED'::onmaru.discovery_run_status]))`

## onmaru.discovery_turns

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| exploration_id | uuid (uuid) | NO |  |
| client_turn_id | uuid (uuid) | NO |  |
| query | text (text) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| run_id | uuid (uuid) | YES |  |
| base_version | integer (int4) | NO | 0 |
| region_code | character varying (varchar) | YES |  |
| clarification_id | character varying (varchar) | YES |  |
| turn_response | jsonb (jsonb) | YES |  |
| ordered_refs | jsonb (jsonb) | YES |  |
| place_reasons | jsonb (jsonb) | YES |  |
| result_reason | character varying (varchar) | YES |  |
| clarification | jsonb (jsonb) | YES |  |
| decision | character varying (varchar) | YES |  |
| loop_round | integer (int4) | NO | 0 |
| need_state | jsonb (jsonb) | YES |  |

- `discovery_turns_exploration_client_turn_uq` (u): `UNIQUE (exploration_id, client_turn_id)`
- `discovery_turns_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `discovery_turns_loop_round_ck` (c): `CHECK (loop_round >= 0 AND loop_round <= 5)`
- `discovery_turns_pkey` (p): `PRIMARY KEY (id)`
- `discovery_turns_query_ck` (c): `CHECK (btrim(query) <> ''::text)`
- `discovery_turns_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id) ON DELETE SET NULL`
- Index `discovery_turns_created_id_idx`: `CREATE INDEX discovery_turns_created_id_idx ON onmaru.discovery_turns USING btree (created_at DESC, id DESC)`
- Index `discovery_turns_exploration_client_turn_uq`: `CREATE UNIQUE INDEX discovery_turns_exploration_client_turn_uq ON onmaru.discovery_turns USING btree (exploration_id, client_turn_id)`
- Index `discovery_turns_exploration_created_at_idx`: `CREATE INDEX discovery_turns_exploration_created_at_idx ON onmaru.discovery_turns USING btree (exploration_id, created_at)`
- Index `discovery_turns_exploration_created_desc_idx`: `CREATE INDEX discovery_turns_exploration_created_desc_idx ON onmaru.discovery_turns USING btree (exploration_id, created_at DESC, id DESC)`
- Index `discovery_turns_pkey`: `CREATE UNIQUE INDEX discovery_turns_pkey ON onmaru.discovery_turns USING btree (id)`

## onmaru.identity_admin_access_token_revocations

| Column | Type | Nullable | Default |
|---|---|---|---|
| jti_hash | character varying (varchar) | NO |  |
| admin_id | uuid (uuid) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| revoked_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `identity_admin_access_token_revocations_admin_id_fkey` (f): `FOREIGN KEY (admin_id) REFERENCES onmaru.identity_admin_accounts(id)`
- `identity_admin_access_token_revocations_hash_ck` (c): `CHECK (jti_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `identity_admin_access_token_revocations_pkey` (p): `PRIMARY KEY (jti_hash)`
- Index `identity_admin_access_token_revocations_expires_at_idx`: `CREATE INDEX identity_admin_access_token_revocations_expires_at_idx ON onmaru.identity_admin_access_token_revocations USING btree (expires_at)`
- Index `identity_admin_access_token_revocations_pkey`: `CREATE UNIQUE INDEX identity_admin_access_token_revocations_pkey ON onmaru.identity_admin_access_token_revocations USING btree (jti_hash)`

## onmaru.identity_admin_accounts

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| email | character varying (varchar) | NO |  |
| password_hash | character varying (varchar) | NO |  |
| nickname | character varying (varchar) | NO |  |
| role | USER-DEFINED (identity_admin_role) | NO |  |
| status | USER-DEFINED (identity_admin_account_status) | NO |  |
| last_login_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |
| updated_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |
| tokens_valid_after | timestamp with time zone (timestamptz) | NO | '-infinity'::timestamp with time zone |

- `identity_admin_accounts_email_ck` (c): `CHECK (length(email::text) >= 3 AND length(email::text) <= 254)`
- `identity_admin_accounts_nickname_ck` (c): `CHECK (length(btrim(nickname::text)) >= 1 AND length(btrim(nickname::text)) <= 80)`
- `identity_admin_accounts_pkey` (p): `PRIMARY KEY (id)`
- Index `identity_admin_accounts_email_lower_uq`: `CREATE UNIQUE INDEX identity_admin_accounts_email_lower_uq ON onmaru.identity_admin_accounts USING btree (lower((email)::text))`
- Index `identity_admin_accounts_pkey`: `CREATE UNIQUE INDEX identity_admin_accounts_pkey ON onmaru.identity_admin_accounts USING btree (id)`

## onmaru.identity_admin_audit_log

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| actor_admin_id | uuid (uuid) | NO |  |
| action | character varying (varchar) | NO |  |
| resource_type | character varying (varchar) | NO |  |
| resource_id | character varying (varchar) | YES |  |
| reason | character varying (varchar) | YES |  |
| note | character varying (varchar) | YES |  |
| before_state | jsonb (jsonb) | YES |  |
| after_state | jsonb (jsonb) | YES |  |
| request_id | uuid (uuid) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `identity_admin_audit_action_ck` (c): `CHECK (length(btrim(action::text)) >= 1 AND length(btrim(action::text)) <= 80)`
- `identity_admin_audit_after_state_ck` (c): `CHECK (after_state IS NULL OR jsonb_typeof(after_state) = 'object'::text)`
- `identity_admin_audit_before_state_ck` (c): `CHECK (before_state IS NULL OR jsonb_typeof(before_state) = 'object'::text)`
- `identity_admin_audit_log_actor_admin_id_fkey` (f): `FOREIGN KEY (actor_admin_id) REFERENCES onmaru.identity_admin_accounts(id)`
- `identity_admin_audit_log_pkey` (p): `PRIMARY KEY (id)`
- `identity_admin_audit_resource_type_ck` (c): `CHECK (length(btrim(resource_type::text)) >= 1 AND length(btrim(resource_type::text)) <= 80)`
- Index `identity_admin_audit_actor_created_idx`: `CREATE INDEX identity_admin_audit_actor_created_idx ON onmaru.identity_admin_audit_log USING btree (actor_admin_id, created_at DESC)`
- Index `identity_admin_audit_log_pkey`: `CREATE UNIQUE INDEX identity_admin_audit_log_pkey ON onmaru.identity_admin_audit_log USING btree (id)`
- Index `identity_admin_audit_resource_created_idx`: `CREATE INDEX identity_admin_audit_resource_created_idx ON onmaru.identity_admin_audit_log USING btree (resource_type, resource_id, created_at DESC)`

## onmaru.identity_admin_sessions

| Column | Type | Nullable | Default |
|---|---|---|---|
| token_hash | character varying (varchar) | NO |  |
| admin_id | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| last_seen_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| revoked_at | timestamp with time zone (timestamptz) | YES |  |
| rotated_to_hash | character varying (varchar) | YES |  |

- `identity_admin_sessions_admin_id_fkey` (f): `FOREIGN KEY (admin_id) REFERENCES onmaru.identity_admin_accounts(id)`
- `identity_admin_sessions_expiry_ck` (c): `CHECK (expires_at > created_at)`
- `identity_admin_sessions_hash_ck` (c): `CHECK (token_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `identity_admin_sessions_pkey` (p): `PRIMARY KEY (token_hash)`
- `identity_admin_sessions_seen_ck` (c): `CHECK (last_seen_at >= created_at)`
- Index `identity_admin_sessions_admin_id_idx`: `CREATE INDEX identity_admin_sessions_admin_id_idx ON onmaru.identity_admin_sessions USING btree (admin_id)`
- Index `identity_admin_sessions_expires_at_idx`: `CREATE INDEX identity_admin_sessions_expires_at_idx ON onmaru.identity_admin_sessions USING btree (expires_at) WHERE (revoked_at IS NULL)`
- Index `identity_admin_sessions_pkey`: `CREATE UNIQUE INDEX identity_admin_sessions_pkey ON onmaru.identity_admin_sessions USING btree (token_hash)`

## onmaru.identity_deletion_ledger

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| requested_at | timestamp with time zone (timestamptz) | NO |  |
| completed_at | timestamp with time zone (timestamptz) | YES |  |
| status | USER-DEFINED (identity_deletion_status) | NO |  |
| reason | character varying (varchar) | NO |  |

- `identity_deletion_ledger_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_deletion_ledger_pkey` (p): `PRIMARY KEY (member_id)`
- Index `identity_deletion_ledger_pkey`: `CREATE UNIQUE INDEX identity_deletion_ledger_pkey ON onmaru.identity_deletion_ledger USING btree (member_id)`

## onmaru.identity_exploration_grants

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| exploration_id | uuid (uuid) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |

- `identity_exploration_grants_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `identity_exploration_grants_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_exploration_grants_pkey` (p): `PRIMARY KEY (member_id, exploration_id)`
- Index `identity_exploration_grants_expires_at_idx`: `CREATE INDEX identity_exploration_grants_expires_at_idx ON onmaru.identity_exploration_grants USING btree (expires_at)`
- Index `identity_exploration_grants_exploration_id_uq`: `CREATE UNIQUE INDEX identity_exploration_grants_exploration_id_uq ON onmaru.identity_exploration_grants USING btree (exploration_id)`
- Index `identity_exploration_grants_pkey`: `CREATE UNIQUE INDEX identity_exploration_grants_pkey ON onmaru.identity_exploration_grants USING btree (member_id, exploration_id)`

## onmaru.identity_external_accounts

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| provider | character varying (varchar) | NO |  |
| issuer | character varying (varchar) | NO |  |
| subject | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `identity_external_accounts_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_external_accounts_pkey` (p): `PRIMARY KEY (id)`
- `identity_external_accounts_provider_issuer_subject_uq` (u): `UNIQUE (provider, issuer, subject)`
- Index `identity_external_accounts_member_id_idx`: `CREATE INDEX identity_external_accounts_member_id_idx ON onmaru.identity_external_accounts USING btree (member_id)`
- Index `identity_external_accounts_pkey`: `CREATE UNIQUE INDEX identity_external_accounts_pkey ON onmaru.identity_external_accounts USING btree (id)`
- Index `identity_external_accounts_provider_issuer_subject_uq`: `CREATE UNIQUE INDEX identity_external_accounts_provider_issuer_subject_uq ON onmaru.identity_external_accounts USING btree (provider, issuer, subject)`

## onmaru.identity_guests

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| token_hash | character varying (varchar) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| revoked_at | timestamp with time zone (timestamptz) | YES |  |

- `identity_guests_pkey` (p): `PRIMARY KEY (id)`
- `identity_guests_token_hash_format_ck` (c): `CHECK (token_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `identity_guests_token_hash_key` (u): `UNIQUE (token_hash)`
- Index `identity_guests_expires_at_idx`: `CREATE INDEX identity_guests_expires_at_idx ON onmaru.identity_guests USING btree (expires_at)`
- Index `identity_guests_pkey`: `CREATE UNIQUE INDEX identity_guests_pkey ON onmaru.identity_guests USING btree (id)`
- Index `identity_guests_retention_expired_idx`: `CREATE INDEX identity_guests_retention_expired_idx ON onmaru.identity_guests USING btree (expires_at, id) WHERE (revoked_at IS NULL)`
- Index `identity_guests_token_hash_key`: `CREATE UNIQUE INDEX identity_guests_token_hash_key ON onmaru.identity_guests USING btree (token_hash)`

## onmaru.identity_member_profiles

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| display_name | character varying (varchar) | NO |  |
| character_id | character varying (varchar) | NO |  |
| background_id | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO |  |
| onboarding_completed | boolean (bool) | NO | false |

- `identity_member_profiles_background_id_ck` (c): `CHECK (background_id::text ~ '^BACKGROUND_(0[1-9]|10)$'::text)`
- `identity_member_profiles_character_id_ck` (c): `CHECK (character_id::text ~ '^CHARACTER_(0[1-9]|10)$'::text)`
- `identity_member_profiles_display_name_ck` (c): `CHECK (display_name::text = btrim(display_name::text) AND char_length(display_name::text) >= 2 AND char_length(display_name::text) <= 20)`
- `identity_member_profiles_display_name_uq` (u): `UNIQUE (display_name)`
- `identity_member_profiles_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `identity_member_profiles_pkey` (p): `PRIMARY KEY (member_id)`
- `identity_member_profiles_updated_at_ck` (c): `CHECK (updated_at >= created_at)`
- Index `identity_member_profiles_display_name_uq`: `CREATE UNIQUE INDEX identity_member_profiles_display_name_uq ON onmaru.identity_member_profiles USING btree (display_name)`
- Index `identity_member_profiles_pkey`: `CREATE UNIQUE INDEX identity_member_profiles_pkey ON onmaru.identity_member_profiles USING btree (member_id)`

## onmaru.identity_member_sanctions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| status | USER-DEFINED (identity_member_sanction_status) | NO |  |
| reason | character varying (varchar) | NO |  |
| starts_at | timestamp with time zone (timestamptz) | NO |  |
| ends_at | timestamp with time zone (timestamptz) | YES |  |
| created_by | uuid (uuid) | NO |  |
| revoked_by | uuid (uuid) | YES |  |
| revoked_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `identity_member_sanctions_created_by_fkey` (f): `FOREIGN KEY (created_by) REFERENCES onmaru.identity_admin_accounts(id)`
- `identity_member_sanctions_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_member_sanctions_period_ck` (c): `CHECK (ends_at IS NULL OR ends_at > starts_at)`
- `identity_member_sanctions_pkey` (p): `PRIMARY KEY (id)`
- `identity_member_sanctions_reason_ck` (c): `CHECK (length(btrim(reason::text)) >= 1 AND length(btrim(reason::text)) <= 300)`
- `identity_member_sanctions_revoked_by_fkey` (f): `FOREIGN KEY (revoked_by) REFERENCES onmaru.identity_admin_accounts(id)`
- Index `identity_member_sanctions_member_id_idx`: `CREATE INDEX identity_member_sanctions_member_id_idx ON onmaru.identity_member_sanctions USING btree (member_id, created_at DESC)`
- Index `identity_member_sanctions_one_active_idx`: `CREATE UNIQUE INDEX identity_member_sanctions_one_active_idx ON onmaru.identity_member_sanctions USING btree (member_id) WHERE ((status = 'ACTIVE'::onmaru.identity_member_sanction_status) AND (revoked_at IS NULL))`
- Index `identity_member_sanctions_pkey`: `CREATE UNIQUE INDEX identity_member_sanctions_pkey ON onmaru.identity_member_sanctions USING btree (id)`

## onmaru.identity_members

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| status | USER-DEFINED (identity_member_status) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `identity_members_pkey` (p): `PRIMARY KEY (id)`
- Index `identity_members_admin_status_page_idx`: `CREATE INDEX identity_members_admin_status_page_idx ON onmaru.identity_members USING btree (status, created_at DESC, id DESC)`
- Index `identity_members_pkey`: `CREATE UNIQUE INDEX identity_members_pkey ON onmaru.identity_members USING btree (id)`

## onmaru.identity_oauth_grants

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO | gen_random_uuid() |
| member_id | uuid (uuid) | NO |  |
| provider | text (text) | NO |  |
| ciphertext | bytea (bytea) | NO |  |
| retry_at | timestamp with time zone (timestamptz) | NO | now() |
| attempts | integer (int4) | NO | 0 |
| fingerprint | bytea (bytea) | NO |  |

- `identity_oauth_grants_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_oauth_grants_member_id_provider_fingerprint_key` (u): `UNIQUE (member_id, provider, fingerprint)`
- `identity_oauth_grants_pkey` (p): `PRIMARY KEY (id)`
- `identity_oauth_grants_provider_check` (c): `CHECK (provider = ANY (ARRAY['GOOGLE'::text, 'NAVER'::text, 'APPLE'::text]))`
- Index `identity_oauth_grants_member_id_provider_fingerprint_key`: `CREATE UNIQUE INDEX identity_oauth_grants_member_id_provider_fingerprint_key ON onmaru.identity_oauth_grants USING btree (member_id, provider, fingerprint)`
- Index `identity_oauth_grants_pkey`: `CREATE UNIQUE INDEX identity_oauth_grants_pkey ON onmaru.identity_oauth_grants USING btree (id)`

## onmaru.identity_oauth_states

| Column | Type | Nullable | Default |
|---|---|---|---|
| state_hash | character varying (varchar) | NO |  |
| guest_id | uuid (uuid) | YES |  |
| browser_nonce_hash | character varying (varchar) | NO |  |
| exploration_id | uuid (uuid) | YES |  |
| provider | character varying (varchar) | NO |  |
| return_path | character varying (varchar) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| consumed_at | timestamp with time zone (timestamptz) | YES |  |
| pkce_verifier_hash | character varying (varchar) | NO |  |

- `identity_oauth_states_browser_nonce_hash_format_ck` (c): `CHECK (browser_nonce_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `identity_oauth_states_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `identity_oauth_states_guest_id_fkey` (f): `FOREIGN KEY (guest_id) REFERENCES onmaru.identity_guests(id)`
- `identity_oauth_states_pkce_verifier_hash_format_ck` (c): `CHECK (pkce_verifier_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `identity_oauth_states_pkey` (p): `PRIMARY KEY (state_hash)`
- `identity_oauth_states_return_path_ck` (c): `CHECK (return_path::text ~~ '/%'::text)`
- `identity_oauth_states_state_hash_format_ck` (c): `CHECK (state_hash::text ~ '^[0-9a-f]{64}$'::text)`
- Index `identity_oauth_states_expires_at_idx`: `CREATE INDEX identity_oauth_states_expires_at_idx ON onmaru.identity_oauth_states USING btree (expires_at)`
- Index `identity_oauth_states_exploration_id_idx`: `CREATE INDEX identity_oauth_states_exploration_id_idx ON onmaru.identity_oauth_states USING btree (exploration_id)`
- Index `identity_oauth_states_guest_id_idx`: `CREATE INDEX identity_oauth_states_guest_id_idx ON onmaru.identity_oauth_states USING btree (guest_id)`
- Index `identity_oauth_states_pkey`: `CREATE UNIQUE INDEX identity_oauth_states_pkey ON onmaru.identity_oauth_states USING btree (state_hash)`

## onmaru.identity_sessions

| Column | Type | Nullable | Default |
|---|---|---|---|
| token_hash | character varying (varchar) | NO |  |
| member_id | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| last_seen_at | timestamp with time zone (timestamptz) | NO |  |
| absolute_expires_at | timestamp with time zone (timestamptz) | NO |  |
| revoked_at | timestamp with time zone (timestamptz) | YES |  |

- `identity_sessions_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `identity_sessions_pkey` (p): `PRIMARY KEY (token_hash)`
- `identity_sessions_seen_window_ck` (c): `CHECK (last_seen_at >= created_at)`
- `identity_sessions_token_hash_format_ck` (c): `CHECK (token_hash::text ~ '^[0-9a-f]{64}$'::text)`
- Index `identity_sessions_absolute_expires_at_idx`: `CREATE INDEX identity_sessions_absolute_expires_at_idx ON onmaru.identity_sessions USING btree (absolute_expires_at)`
- Index `identity_sessions_member_id_idx`: `CREATE INDEX identity_sessions_member_id_idx ON onmaru.identity_sessions USING btree (member_id)`
- Index `identity_sessions_pkey`: `CREATE UNIQUE INDEX identity_sessions_pkey ON onmaru.identity_sessions USING btree (token_hash)`
- Index `identity_sessions_retention_expired_idx`: `CREATE INDEX identity_sessions_retention_expired_idx ON onmaru.identity_sessions USING btree (absolute_expires_at, token_hash) WHERE (revoked_at IS NULL)`

## onmaru.identity_valid_guests

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | YES |  |
| token_hash | character varying (varchar) | YES |  |
| expires_at | timestamp with time zone (timestamptz) | YES |  |


## onmaru.identity_valid_oauth_states

| Column | Type | Nullable | Default |
|---|---|---|---|
| state_hash | character varying (varchar) | YES |  |
| guest_id | uuid (uuid) | YES |  |
| browser_nonce_hash | character varying (varchar) | YES |  |
| exploration_id | uuid (uuid) | YES |  |
| provider | character varying (varchar) | YES |  |
| return_path | character varying (varchar) | YES |  |
| expires_at | timestamp with time zone (timestamptz) | YES |  |


## onmaru.identity_valid_sessions

| Column | Type | Nullable | Default |
|---|---|---|---|
| token_hash | character varying (varchar) | YES |  |
| member_id | uuid (uuid) | YES |  |
| created_at | timestamp with time zone (timestamptz) | YES |  |
| last_seen_at | timestamp with time zone (timestamptz) | YES |  |
| absolute_expires_at | timestamp with time zone (timestamptz) | YES |  |


## onmaru.insights_concentration_observations

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| target_id | uuid (uuid) | NO |  |
| basis_date | date (date) | NO |  |
| metric_type | character varying (varchar) | NO |  |
| value | numeric (numeric) | NO |  |
| unit | character varying (varchar) | NO |  |
| source_observed_at | timestamp with time zone (timestamptz) | YES |  |
| fetched_at | timestamp with time zone (timestamptz) | NO |  |

- `insights_concentration_observations_metric_type_ck` (c): `CHECK (metric_type::text = ANY (ARRAY['VISITOR_COUNT'::character varying, 'CONGESTION_SCORE'::character varying, 'SURGE_MULTIPLIER'::character varying]::text[]))`
- `insights_concentration_observations_pkey` (p): `PRIMARY KEY (revision_id, target_id, basis_date, metric_type)`
- `insights_concentration_observations_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `insights_concentration_observations_target_id_fkey` (f): `FOREIGN KEY (target_id) REFERENCES onmaru.insights_tourism_targets(id)`
- `insights_concentration_observations_unit_ck` (c): `CHECK (unit::text = ANY (ARRAY['persons'::character varying, 'score'::character varying, 'multiplier'::character varying]::text[]))`
- `insights_concentration_observations_value_range_ck` (c): `CHECK (metric_type::text = 'VISITOR_COUNT'::text AND unit::text = 'persons'::text AND value >= 0::numeric OR metric_type::text = 'CONGESTION_SCORE'::text AND unit::text = 'score'::text AND value >= 0::numeric AND value <= 100::numeric OR metric_type::text = 'SURGE_MULTIPLIER'::text AND unit::text = 'multiplier'::text AND value >= 0::numeric)`
- Index `insights_concentration_observations_pkey`: `CREATE UNIQUE INDEX insights_concentration_observations_pkey ON onmaru.insights_concentration_observations USING btree (revision_id, target_id, basis_date, metric_type)`
- Index `insights_concentration_observations_target_basis_date_idx`: `CREATE INDEX insights_concentration_observations_target_basis_date_idx ON onmaru.insights_concentration_observations USING btree (target_id, basis_date)`

## onmaru.insights_target_place_links

| Column | Type | Nullable | Default |
|---|---|---|---|
| target_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| match_method | character varying (varchar) | NO |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |

- `insights_target_place_links_match_method_ck` (c): `CHECK (btrim(match_method::text) <> ''::text)`
- `insights_target_place_links_pkey` (p): `PRIMARY KEY (target_id)`
- `insights_target_place_links_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `insights_target_place_links_target_id_fkey` (f): `FOREIGN KEY (target_id) REFERENCES onmaru.insights_tourism_targets(id)`
- Index `insights_target_place_links_pkey`: `CREATE UNIQUE INDEX insights_target_place_links_pkey ON onmaru.insights_target_place_links USING btree (target_id)`
- Index `insights_target_place_links_place_id_idx`: `CREATE INDEX insights_target_place_links_place_id_idx ON onmaru.insights_target_place_links USING btree (place_id)`

## onmaru.insights_tourism_targets

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| provider | character varying (varchar) | NO |  |
| source_target_key | character varying (varchar) | NO |  |
| region_id | uuid (uuid) | NO |  |
| source_name | character varying (varchar) | NO |  |

- `insights_tourism_targets_pkey` (p): `PRIMARY KEY (id)`
- `insights_tourism_targets_provider_ck` (c): `CHECK (btrim(provider::text) <> ''::text)`
- `insights_tourism_targets_provider_source_target_key_uq` (u): `UNIQUE (provider, source_target_key)`
- `insights_tourism_targets_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `insights_tourism_targets_source_name_ck` (c): `CHECK (btrim(source_name::text) <> ''::text)`
- `insights_tourism_targets_source_target_key_ck` (c): `CHECK (btrim(source_target_key::text) <> ''::text)`
- Index `insights_tourism_targets_pkey`: `CREATE UNIQUE INDEX insights_tourism_targets_pkey ON onmaru.insights_tourism_targets USING btree (id)`
- Index `insights_tourism_targets_provider_source_target_key_uq`: `CREATE UNIQUE INDEX insights_tourism_targets_provider_source_target_key_uq ON onmaru.insights_tourism_targets USING btree (provider, source_target_key)`
- Index `insights_tourism_targets_region_id_idx`: `CREATE INDEX insights_tourism_targets_region_id_idx ON onmaru.insights_tourism_targets USING btree (region_id)`

## onmaru.insights_visitor_observations

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| region_id | uuid (uuid) | NO |  |
| basis_date | date (date) | NO |  |
| visitor_type | character varying (varchar) | NO |  |
| provider | character varying (varchar) | NO |  |
| spatial_level | character varying (varchar) | NO |  |
| visitor_count | bigint (int8) | YES |  |
| source_observed_at | timestamp with time zone (timestamptz) | YES |  |
| fetched_at | timestamp with time zone (timestamptz) | NO |  |
| coverage_status | character varying (varchar) | NO | 'COMPLETE'::character varying |

- `insights_visitor_observations_count_ck` (c): `CHECK (visitor_count >= 0)`
- `insights_visitor_observations_coverage_status_ck` (c): `CHECK (coverage_status::text = ANY (ARRAY['COMPLETE'::character varying, 'PARTIAL'::character varying, 'NOT_AVAILABLE'::character varying, 'STALE'::character varying]::text[]))`
- `insights_visitor_observations_pkey` (p): `PRIMARY KEY (revision_id, region_id, basis_date, visitor_type)`
- `insights_visitor_observations_provider_ck` (c): `CHECK (btrim(provider::text) <> ''::text)`
- `insights_visitor_observations_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `insights_visitor_observations_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `insights_visitor_observations_spatial_level_ck` (c): `CHECK (spatial_level::text = ANY (ARRAY['COUNTRY'::character varying, 'PROVINCE'::character varying, 'CITY'::character varying, 'DISTRICT'::character varying, 'SIDO'::character varying, 'SIGUNGU'::character varying]::text[]))`
- `insights_visitor_observations_visitor_type_ck` (c): `CHECK (btrim(visitor_type::text) <> ''::text)`
- Index `insights_visitor_observations_active_lookup_idx`: `CREATE INDEX insights_visitor_observations_active_lookup_idx ON onmaru.insights_visitor_observations USING btree (revision_id, region_id, basis_date DESC, fetched_at DESC) WHERE (((coverage_status)::text = 'COMPLETE'::text) AND (visitor_count IS NOT NULL))`
- Index `insights_visitor_observations_pkey`: `CREATE UNIQUE INDEX insights_visitor_observations_pkey ON onmaru.insights_visitor_observations USING btree (revision_id, region_id, basis_date, visitor_type)`
- Index `insights_visitor_observations_region_basis_date_idx`: `CREATE INDEX insights_visitor_observations_region_basis_date_idx ON onmaru.insights_visitor_observations USING btree (region_id, basis_date)`

## onmaru.journey_ai_credit_ledger

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | character varying (varchar) | NO |  |
| period | date (date) | NO |  |
| request_id | character varying (varchar) | NO |  |
| idempotency_key | character varying (varchar) | NO |  |
| state | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `journey_ai_credit_ledger_member_id_idempotency_key_key` (u): `UNIQUE (member_id, idempotency_key)`
- `journey_ai_credit_ledger_pkey` (p): `PRIMARY KEY (id)`
- `journey_ai_credit_ledger_state_check` (c): `CHECK (state::text = ANY (ARRAY['RESERVED'::character varying, 'CHARGED'::character varying, 'RELEASED'::character varying]::text[]))`
- Index `journey_ai_credit_ledger_member_id_idempotency_key_key`: `CREATE UNIQUE INDEX journey_ai_credit_ledger_member_id_idempotency_key_key ON onmaru.journey_ai_credit_ledger USING btree (member_id, idempotency_key)`
- Index `journey_ai_credit_ledger_pkey`: `CREATE UNIQUE INDEX journey_ai_credit_ledger_pkey ON onmaru.journey_ai_credit_ledger USING btree (id)`
- Index `journey_ai_credit_ledger_retention_idx`: `CREATE INDEX journey_ai_credit_ledger_retention_idx ON onmaru.journey_ai_credit_ledger USING btree (created_at)`

## onmaru.journey_ai_credit_period

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | character varying (varchar) | NO |  |
| period | date (date) | NO |  |
| charged_count | integer (int4) | NO | 0 |
| reserved_count | integer (int4) | NO | 0 |

- `journey_ai_credit_period_check` (c): `CHECK (charged_count >= 0 AND reserved_count >= 0 AND (charged_count + reserved_count) <= 20)`
- `journey_ai_credit_period_pkey` (p): `PRIMARY KEY (member_id, period)`
- Index `journey_ai_credit_period_pkey`: `CREATE UNIQUE INDEX journey_ai_credit_period_pkey ON onmaru.journey_ai_credit_period USING btree (member_id, period)`

## onmaru.journey_diagnostic_aggregates

| Column | Type | Nullable | Default |
|---|---|---|---|
| bucket_start | timestamp with time zone (timestamptz) | NO |  |
| bucket_kind | character varying (varchar) | NO |  |
| metrics | jsonb (jsonb) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |

- `journey_diagnostic_aggregates_bucket_kind_check` (c): `CHECK (bucket_kind::text = ANY (ARRAY['HOUR'::character varying, 'DAY'::character varying]::text[]))`
- `journey_diagnostic_aggregates_metrics_check` (c): `CHECK (jsonb_typeof(metrics) = 'object'::text)`
- `journey_diagnostic_aggregates_pkey` (p): `PRIMARY KEY (bucket_start, bucket_kind)`
- Index `journey_diagnostic_aggregates_pkey`: `CREATE UNIQUE INDEX journey_diagnostic_aggregates_pkey ON onmaru.journey_diagnostic_aggregates USING btree (bucket_start, bucket_kind)`

## onmaru.journey_diagnostic_alerts

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| window_start | timestamp with time zone (timestamptz) | NO |  |
| rule | character varying (varchar) | NO |  |
| policy_version | character varying (varchar) | NO |  |
| metrics | jsonb (jsonb) | NO |  |
| state | character varying (varchar) | NO | 'PENDING'::character varying |
| attempts | integer (int4) | NO | 0 |
| lease_token | uuid (uuid) | YES |  |
| lease_until | timestamp with time zone (timestamptz) | YES |  |
| next_attempt_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |
| created_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |
| delivered_at | timestamp with time zone (timestamptz) | YES |  |

- `journey_diagnostic_alerts_attempts_check` (c): `CHECK (attempts >= 0 AND attempts <= 5)`
- `journey_diagnostic_alerts_check` (c): `CHECK ((state::text = 'CLAIMED'::text) = (lease_token IS NOT NULL AND lease_until IS NOT NULL))`
- `journey_diagnostic_alerts_metrics_check` (c): `CHECK (jsonb_typeof(metrics) = 'object'::text)`
- `journey_diagnostic_alerts_pkey` (p): `PRIMARY KEY (id)`
- `journey_diagnostic_alerts_rule_check` (c): `CHECK (rule::text = ANY (ARRAY['NON_ANSWER_PROXY_RATE'::character varying, 'ANSWER_PROXY_RATE_DROP'::character varying, 'BACKEND_P95_MS'::character varying, 'PROVIDER_ERROR_RATE'::character varying]::text[]))`
- `journey_diagnostic_alerts_state_check` (c): `CHECK (state::text = ANY (ARRAY['PENDING'::character varying, 'CLAIMED'::character varying, 'DELIVERED'::character varying, 'DEAD'::character varying]::text[]))`
- `journey_diagnostic_alerts_window_start_rule_policy_version_key` (u): `UNIQUE (window_start, rule, policy_version)`
- Index `journey_diagnostic_alerts_pending_idx`: `CREATE INDEX journey_diagnostic_alerts_pending_idx ON onmaru.journey_diagnostic_alerts USING btree (next_attempt_at) WHERE ((state)::text = ANY ((ARRAY['PENDING'::character varying, 'CLAIMED'::character varying])::text[]))`
- Index `journey_diagnostic_alerts_pkey`: `CREATE UNIQUE INDEX journey_diagnostic_alerts_pkey ON onmaru.journey_diagnostic_alerts USING btree (id)`
- Index `journey_diagnostic_alerts_window_start_rule_policy_version_key`: `CREATE UNIQUE INDEX journey_diagnostic_alerts_window_start_rule_policy_version_key ON onmaru.journey_diagnostic_alerts USING btree (window_start, rule, policy_version)`

## onmaru.journey_diagnostic_local_receipts

| Column | Type | Nullable | Default |
|---|---|---|---|
| alert_id | uuid (uuid) | NO |  |
| received_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |

- `journey_diagnostic_local_receipts_alert_id_fkey` (f): `FOREIGN KEY (alert_id) REFERENCES onmaru.journey_diagnostic_alerts(id) ON DELETE CASCADE`
- `journey_diagnostic_local_receipts_pkey` (p): `PRIMARY KEY (alert_id)`
- Index `journey_diagnostic_local_receipts_pkey`: `CREATE UNIQUE INDEX journey_diagnostic_local_receipts_pkey ON onmaru.journey_diagnostic_local_receipts USING btree (alert_id)`

## onmaru.journey_query_grants

| Column | Type | Nullable | Default |
|---|---|---|---|
| token_hash | character (bpchar) | NO |  |
| run_id | uuid (uuid) | NO |  |
| plan_hash | character varying (varchar) | NO |  |
| filters | jsonb (jsonb) | NO |  |
| canonical_fields | jsonb (jsonb) | NO |  |
| versions | jsonb (jsonb) | NO |  |
| max_places | integer (int4) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| consumed_at | timestamp with time zone (timestamptz) | YES |  |

- `journey_query_grants_consumed_ck` (c): `CHECK (consumed_at IS NULL OR consumed_at >= created_at)`
- `journey_query_grants_expiry_ck` (c): `CHECK (expires_at > created_at)`
- `journey_query_grants_json_shape_ck` (c): `CHECK (jsonb_typeof(filters) = 'object'::text AND jsonb_typeof(canonical_fields) = 'array'::text AND jsonb_typeof(versions) = 'object'::text)`
- `journey_query_grants_max_places_ck` (c): `CHECK (max_places >= 1 AND max_places <= 5)`
- `journey_query_grants_pkey` (p): `PRIMARY KEY (token_hash)`
- `journey_query_grants_plan_hash_ck` (c): `CHECK (plan_hash::text ~ '^sha256:[a-f0-9]{64}$'::text)`
- `journey_query_grants_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id) ON DELETE CASCADE`
- `journey_query_grants_token_hash_ck` (c): `CHECK (token_hash ~ '^[a-f0-9]{64}$'::text)`
- Index `journey_query_grants_pkey`: `CREATE UNIQUE INDEX journey_query_grants_pkey ON onmaru.journey_query_grants USING btree (token_hash)`
- Index `journey_query_grants_run_id_uidx`: `CREATE UNIQUE INDEX journey_query_grants_run_id_uidx ON onmaru.journey_query_grants USING btree (run_id)`

## onmaru.journey_queue_intents

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| run_id | uuid (uuid) | YES |  |
| member_id | character varying (varchar) | NO |  |
| request_id | character varying (varchar) | NO |  |
| idempotency_key | character varying (varchar) | NO |  |
| monthly_ledger_id | uuid (uuid) | YES |  |
| state | character varying (varchar) | NO |  |
| attempt | integer (int4) | NO | 0 |
| lease_until | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |
| lease_owner | character varying (varchar) | YES |  |
| exploration_id | uuid (uuid) | YES |  |
| actor_key | character varying (varchar) | YES |  |
| base_version | integer (int4) | YES |  |
| requested_status | character varying (varchar) | NO | 'QUEUED'::character varying |
| requested_created_at | timestamp with time zone (timestamptz) | YES |  |
| requested_deadline_at | timestamp with time zone (timestamptz) | YES |  |
| generation | integer (int4) | YES |  |
| engine | character varying (varchar) | YES |  |
| payload_version | integer (int4) | NO | 1 |
| request_hash | character varying (varchar) | YES |  |

- `journey_queue_intents_attempt_check` (c): `CHECK (attempt >= 0)`
- `journey_queue_intents_exploration_id_fkey` (f): `FOREIGN KEY (exploration_id) REFERENCES onmaru.discovery_explorations(id)`
- `journey_queue_intents_member_id_idempotency_key_key` (u): `UNIQUE (member_id, idempotency_key)`
- `journey_queue_intents_member_id_request_id_key` (u): `UNIQUE (member_id, request_id)`
- `journey_queue_intents_monthly_ledger_id_fkey` (f): `FOREIGN KEY (monthly_ledger_id) REFERENCES onmaru.journey_ai_credit_ledger(id)`
- `journey_queue_intents_payload_version_ck` (c): `CHECK (payload_version = 1)`
- `journey_queue_intents_pkey` (p): `PRIMARY KEY (id)`
- `journey_queue_intents_request_hash_ck` (c): `CHECK (request_hash IS NULL OR btrim(request_hash::text) <> ''::text)`
- `journey_queue_intents_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id) ON DELETE CASCADE`
- `journey_queue_intents_run_id_key` (u): `UNIQUE (run_id)`
- `journey_queue_intents_state_check` (c): `CHECK (state::text = ANY (ARRAY['RESERVED'::character varying, 'ENQUEUED'::character varying, 'CONSUMED'::character varying, 'FAILED'::character varying]::text[]))`
- Index `journey_queue_intents_exploration_idx`: `CREATE INDEX journey_queue_intents_exploration_idx ON onmaru.journey_queue_intents USING btree (exploration_id)`
- Index `journey_queue_intents_lease_idx`: `CREATE INDEX journey_queue_intents_lease_idx ON onmaru.journey_queue_intents USING btree (state, lease_until, lease_owner)`
- Index `journey_queue_intents_member_id_idempotency_key_key`: `CREATE UNIQUE INDEX journey_queue_intents_member_id_idempotency_key_key ON onmaru.journey_queue_intents USING btree (member_id, idempotency_key)`
- Index `journey_queue_intents_member_id_request_id_key`: `CREATE UNIQUE INDEX journey_queue_intents_member_id_request_id_key ON onmaru.journey_queue_intents USING btree (member_id, request_id)`
- Index `journey_queue_intents_pkey`: `CREATE UNIQUE INDEX journey_queue_intents_pkey ON onmaru.journey_queue_intents USING btree (id)`
- Index `journey_queue_intents_recovery_idx`: `CREATE INDEX journey_queue_intents_recovery_idx ON onmaru.journey_queue_intents USING btree (state, lease_until)`
- Index `journey_queue_intents_request_hash_uq`: `CREATE UNIQUE INDEX journey_queue_intents_request_hash_uq ON onmaru.journey_queue_intents USING btree (member_id, request_hash) WHERE (request_hash IS NOT NULL)`
- Index `journey_queue_intents_run_id_key`: `CREATE UNIQUE INDEX journey_queue_intents_run_id_key ON onmaru.journey_queue_intents USING btree (run_id)`

## onmaru.journey_run_ai_bindings

| Column | Type | Nullable | Default |
|---|---|---|---|
| run_id | uuid (uuid) | NO |  |
| plan_hash | character varying (varchar) | NO |  |
| last_ordinal | integer (int4) | NO | 0 |
| last_stage | character varying (varchar) | YES |  |
| bound_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO |  |

- `journey_run_ai_bindings_expiry_ck` (c): `CHECK (expires_at > bound_at)`
- `journey_run_ai_bindings_ordinal_ck` (c): `CHECK (last_ordinal >= 0)`
- `journey_run_ai_bindings_pkey` (p): `PRIMARY KEY (run_id)`
- `journey_run_ai_bindings_plan_hash_ck` (c): `CHECK (plan_hash::text ~ '^sha256:[a-f0-9]{64}$'::text)`
- `journey_run_ai_bindings_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.discovery_runs(id) ON DELETE CASCADE`
- `journey_run_ai_bindings_stage_ck` (c): `CHECK (last_stage IS NULL OR (last_stage::text = ANY (ARRAY['INTERPRETING'::character varying, 'RETRIEVING'::character varying, 'SELECTING_EVIDENCE'::character varying, 'GENERATING'::character varying, 'VALIDATING'::character varying, 'PERSISTING'::character varying]::text[])))`
- Index `journey_run_ai_bindings_pkey`: `CREATE UNIQUE INDEX journey_run_ai_bindings_pkey ON onmaru.journey_run_ai_bindings USING btree (run_id)`

## onmaru.journey_saved_journeys

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| source_exploration_id | uuid (uuid) | YES |  |
| source_version | integer (int4) | NO |  |
| saved_at | timestamp with time zone (timestamptz) | NO |  |
| title | character varying (varchar) | NO |  |
| snapshot | jsonb (jsonb) | NO |  |
| snapshot_hash | character varying (varchar) | NO |  |

- `journey_saved_journeys_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `journey_saved_journeys_member_source_version_uq` (u): `UNIQUE (member_id, source_exploration_id, source_version)`
- `journey_saved_journeys_pkey` (p): `PRIMARY KEY (id)`
- `journey_saved_journeys_snapshot_hash_ck` (c): `CHECK (btrim(snapshot_hash::text) <> ''::text)`
- `journey_saved_journeys_snapshot_object_ck` (c): `CHECK (jsonb_typeof(snapshot) = 'object'::text)`
- `journey_saved_journeys_source_exploration_id_fkey` (f): `FOREIGN KEY (source_exploration_id) REFERENCES onmaru.discovery_explorations(id) ON DELETE SET NULL`
- `journey_saved_journeys_source_version_ck` (c): `CHECK (source_version >= 0)`
- `journey_saved_journeys_title_ck` (c): `CHECK (btrim(title::text) <> ''::text)`
- Index `journey_saved_journeys_member_saved_at_idx`: `CREATE INDEX journey_saved_journeys_member_saved_at_idx ON onmaru.journey_saved_journeys USING btree (member_id, saved_at, id)`
- Index `journey_saved_journeys_member_source_version_uq`: `CREATE UNIQUE INDEX journey_saved_journeys_member_source_version_uq ON onmaru.journey_saved_journeys USING btree (member_id, source_exploration_id, source_version)`
- Index `journey_saved_journeys_pkey`: `CREATE UNIQUE INDEX journey_saved_journeys_pkey ON onmaru.journey_saved_journeys USING btree (id)`

## onmaru.journey_saved_odii_stories

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| story_id | character varying (varchar) | NO |  |
| saved_at | timestamp with time zone (timestamptz) | NO |  |

- `journey_saved_odii_stories_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `journey_saved_odii_stories_member_story_uq` (u): `UNIQUE (member_id, story_id)`
- `journey_saved_odii_stories_pkey` (p): `PRIMARY KEY (id)`
- `journey_saved_odii_stories_story_id_ck` (c): `CHECK (btrim(story_id::text) <> ''::text)`
- Index `journey_saved_odii_stories_member_story_uq`: `CREATE UNIQUE INDEX journey_saved_odii_stories_member_story_uq ON onmaru.journey_saved_odii_stories USING btree (member_id, story_id)`
- Index `journey_saved_odii_stories_pkey`: `CREATE UNIQUE INDEX journey_saved_odii_stories_pkey ON onmaru.journey_saved_odii_stories USING btree (id)`
- Index `journey_saved_odii_stories_saved_at_idx`: `CREATE INDEX journey_saved_odii_stories_saved_at_idx ON onmaru.journey_saved_odii_stories USING btree (saved_at, id)`
- Index `journey_saved_odii_stories_story_saved_at_idx`: `CREATE INDEX journey_saved_odii_stories_story_saved_at_idx ON onmaru.journey_saved_odii_stories USING btree (story_id, saved_at)`

## onmaru.journey_saved_places

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| place_id | character varying (varchar) | NO |  |
| saved_at | timestamp with time zone (timestamptz) | NO |  |

- `journey_saved_places_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `journey_saved_places_member_place_uq` (u): `UNIQUE (member_id, place_id)`
- `journey_saved_places_pkey` (p): `PRIMARY KEY (id)`
- `journey_saved_places_place_id_ck` (c): `CHECK (btrim(place_id::text) <> ''::text)`
- Index `journey_saved_places_member_place_uq`: `CREATE UNIQUE INDEX journey_saved_places_member_place_uq ON onmaru.journey_saved_places USING btree (member_id, place_id)`
- Index `journey_saved_places_pkey`: `CREATE UNIQUE INDEX journey_saved_places_pkey ON onmaru.journey_saved_places USING btree (id)`
- Index `journey_saved_places_place_saved_at_idx`: `CREATE INDEX journey_saved_places_place_saved_at_idx ON onmaru.journey_saved_places USING btree (place_id, saved_at)`
- Index `journey_saved_places_saved_at_idx`: `CREATE INDEX journey_saved_places_saved_at_idx ON onmaru.journey_saved_places USING btree (saved_at, id)`

## onmaru.journey_saved_resources

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| resource_type | USER-DEFINED (journey_saved_resource_type) | NO |  |
| resource_id | uuid (uuid) | NO |  |
| saved_at | timestamp with time zone (timestamptz) | NO |  |

- `journey_saved_resources_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `journey_saved_resources_member_resource_uq` (u): `UNIQUE (member_id, resource_type, resource_id)`
- `journey_saved_resources_pkey` (p): `PRIMARY KEY (id)`
- Index `journey_saved_resources_member_resource_uq`: `CREATE UNIQUE INDEX journey_saved_resources_member_resource_uq ON onmaru.journey_saved_resources USING btree (member_id, resource_type, resource_id)`
- Index `journey_saved_resources_member_type_saved_at_idx`: `CREATE INDEX journey_saved_resources_member_type_saved_at_idx ON onmaru.journey_saved_resources USING btree (member_id, resource_type, saved_at, id)`
- Index `journey_saved_resources_pkey`: `CREATE UNIQUE INDEX journey_saved_resources_pkey ON onmaru.journey_saved_resources USING btree (id)`

## onmaru.journey_turn_diagnostics

| Column | Type | Nullable | Default |
|---|---|---|---|
| turn_id | uuid (uuid) | NO |  |
| run_id | uuid (uuid) | NO |  |
| member_id_hash | character varying (varchar) | YES |  |
| masked_query | character varying (varchar) | YES |  |
| step_summary | jsonb (jsonb) | NO | '{}'::jsonb |
| failure_code | character varying (varchar) | YES |  |
| stage_latencies_ms | jsonb (jsonb) | NO | '{}'::jsonb |
| versions | jsonb (jsonb) | NO | '{}'::jsonb |
| status | character varying (varchar) | NO |  |
| outcome | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |
| finalized_at | timestamp with time zone (timestamptz) | YES |  |
| observed_at | timestamp with time zone (timestamptz) | YES |  |

- `journey_turn_diagnostics_failure_code_check` (c): `CHECK (failure_code IS NULL OR failure_code::text ~ '^[A-Z][A-Z0-9_]{0,63}$'::text)`
- `journey_turn_diagnostics_member_id_hash_check` (c): `CHECK (member_id_hash IS NULL OR member_id_hash::text ~ '^[a-f0-9]{64}$'::text)`
- `journey_turn_diagnostics_pkey` (p): `PRIMARY KEY (turn_id)`
- `journey_turn_diagnostics_stage_latencies_ms_check` (c): `CHECK (jsonb_typeof(stage_latencies_ms) = 'object'::text)`
- `journey_turn_diagnostics_step_summary_check` (c): `CHECK (jsonb_typeof(step_summary) = 'object'::text)`
- `journey_turn_diagnostics_turn_id_fkey` (f): `FOREIGN KEY (turn_id) REFERENCES onmaru.discovery_turns(id) ON DELETE CASCADE`
- `journey_turn_diagnostics_versions_check` (c): `CHECK (jsonb_typeof(versions) = 'object'::text)`
- Index `journey_turn_diagnostics_observation_idx`: `CREATE INDEX journey_turn_diagnostics_observation_idx ON onmaru.journey_turn_diagnostics USING btree (finalized_at) WHERE (observed_at IS NULL)`
- Index `journey_turn_diagnostics_pkey`: `CREATE UNIQUE INDEX journey_turn_diagnostics_pkey ON onmaru.journey_turn_diagnostics USING btree (turn_id)`
- Index `journey_turn_diagnostics_retention_idx`: `CREATE INDEX journey_turn_diagnostics_retention_idx ON onmaru.journey_turn_diagnostics USING btree (created_at)`
- Index `journey_turn_diagnostics_run_idx`: `CREATE INDEX journey_turn_diagnostics_run_idx ON onmaru.journey_turn_diagnostics USING btree (run_id)`

## onmaru.journey_turn_reactions

| Column | Type | Nullable | Default |
|---|---|---|---|
| turn_id | uuid (uuid) | NO |  |
| event_id | uuid (uuid) | NO |  |
| event_type | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | clock_timestamp() |

- `journey_turn_reactions_event_type_check` (c): `CHECK (event_type::text = ANY (ARRAY['CLARIFICATION_CHOICE'::character varying, 'CLARIFICATION_FREE_INPUT'::character varying, 'CLARIFICATION_SKIP'::character varying, 'CHIP_EDIT'::character varying, 'CARD_CLICK'::character varying, 'LIKE'::character varying, 'DISLIKE'::character varying, 'NO_RESPONSE_EXIT'::character varying]::text[]))`
- `journey_turn_reactions_pkey` (p): `PRIMARY KEY (turn_id, event_id)`
- `journey_turn_reactions_turn_id_fkey` (f): `FOREIGN KEY (turn_id) REFERENCES onmaru.discovery_turns(id) ON DELETE CASCADE`
- Index `journey_turn_reactions_pkey`: `CREATE UNIQUE INDEX journey_turn_reactions_pkey ON onmaru.journey_turn_reactions USING btree (turn_id, event_id)`
- Index `journey_turn_reactions_retention_idx`: `CREATE INDEX journey_turn_reactions_retention_idx ON onmaru.journey_turn_reactions USING btree (created_at)`

## onmaru.k_content_active_candidate_labels

| Column | Type | Nullable | Default |
|---|---|---|---|
| batch_id | uuid (uuid) | YES |  |
| content_id | character varying (varchar) | YES |  |
| source_hash | character (bpchar) | YES |  |
| decision | character varying (varchar) | YES |  |
| reason_code | character varying (varchar) | YES |  |
| role | character varying (varchar) | YES |  |
| research_status | character varying (varchar) | YES |  |
| label | jsonb (jsonb) | YES |  |


## onmaru.k_content_aliases

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| alias_text | character varying (varchar) | NO |  |
| normalized_alias | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_aliases_alias_text_check` (c): `CHECK (btrim(alias_text::text) <> ''::text)`
- `k_content_aliases_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_aliases_k_content_id_normalized_alias_key` (u): `UNIQUE (k_content_id, normalized_alias)`
- `k_content_aliases_normalized_alias_check` (c): `CHECK (btrim(normalized_alias::text) <> ''::text)`
- `k_content_aliases_pkey` (p): `PRIMARY KEY (id)`
- Index `k_content_alias_lookup_idx`: `CREATE INDEX k_content_alias_lookup_idx ON onmaru.k_content_aliases USING btree (normalized_alias)`
- Index `k_content_aliases_k_content_id_normalized_alias_key`: `CREATE UNIQUE INDEX k_content_aliases_k_content_id_normalized_alias_key ON onmaru.k_content_aliases USING btree (k_content_id, normalized_alias)`
- Index `k_content_aliases_pkey`: `CREATE UNIQUE INDEX k_content_aliases_pkey ON onmaru.k_content_aliases USING btree (id)`

## onmaru.k_content_appearance_contexts

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| relation_id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| unit_id | uuid (uuid) | YES |  |
| evidence_id | uuid (uuid) | NO |  |
| scene_description | text (text) | YES |  |
| document_location | text (text) | YES |  |

- `k_content_appearance_contexts_evidence_id_relation_id_fkey` (f): `FOREIGN KEY (evidence_id, relation_id) REFERENCES onmaru.k_content_relation_evidence(id, relation_id)`
- `k_content_appearance_contexts_pkey` (p): `PRIMARY KEY (id)`
- `k_content_appearance_contexts_relation_id_k_content_id_fkey` (f): `FOREIGN KEY (relation_id, k_content_id) REFERENCES onmaru.k_content_place_relations(id, k_content_id)`
- `k_content_appearance_contexts_unit_id_k_content_id_fkey` (f): `FOREIGN KEY (unit_id, k_content_id) REFERENCES onmaru.k_content_units(id, k_content_id)`
- Index `k_content_appearance_contexts_pkey`: `CREATE UNIQUE INDEX k_content_appearance_contexts_pkey ON onmaru.k_content_appearance_contexts USING btree (id)`

## onmaru.k_content_candidate_labels

| Column | Type | Nullable | Default |
|---|---|---|---|
| batch_id | uuid (uuid) | NO |  |
| content_id | character varying (varchar) | NO |  |
| source_hash | character (bpchar) | NO |  |
| decision | character varying (varchar) | NO |  |
| reason_code | character varying (varchar) | NO |  |
| role | character varying (varchar) | YES |  |
| research_status | character varying (varchar) | NO |  |
| label | jsonb (jsonb) | NO |  |

- `k_content_candidate_labels_batch_id_fkey` (f): `FOREIGN KEY (batch_id) REFERENCES onmaru.k_content_label_batches(id)`
- `k_content_candidate_labels_check` (c): `CHECK ((label ->> 'contentId'::text) = content_id::text)`
- `k_content_candidate_labels_check1` (c): `CHECK ((label ->> 'sourceHash'::text) = source_hash::text)`
- `k_content_candidate_labels_check2` (c): `CHECK ((label ->> 'decision'::text) = decision::text)`
- `k_content_candidate_labels_check3` (c): `CHECK ((label ->> 'kcontentsResearchStatus'::text) = research_status::text)`
- `k_content_candidate_labels_check4` (c): `CHECK ((((label -> 'evidenceAudit'::text) ->> 'contentId'::text) = content_id::text) IS TRUE)`
- `k_content_candidate_labels_content_id_check` (c): `CHECK (content_id::text ~ '^[0-9]+$'::text)`
- `k_content_candidate_labels_decision_check` (c): `CHECK (decision::text = ANY (ARRAY['INCLUDE'::character varying, 'REVIEW'::character varying, 'EXCLUDE'::character varying]::text[]))`
- `k_content_candidate_labels_label_check` (c): `CHECK (jsonb_typeof(label) = 'object'::text)`
- `k_content_candidate_labels_label_check1` (c): `CHECK ((jsonb_typeof(label -> 'evidenceAudit'::text) = 'object'::text) IS TRUE)`
- `k_content_candidate_labels_label_check2` (c): `CHECK ((jsonb_typeof(label -> 'placeSummaryPoints'::text) = 'array'::text) IS TRUE)`
- `k_content_candidate_labels_label_check3` (c): `CHECK ((jsonb_array_length(label -> 'placeSummaryPoints'::text) = 3) IS TRUE)`
- `k_content_candidate_labels_official_work_check` (c): `CHECK ((label -> 'officialWorkResearch'::text) IS NULL OR (jsonb_typeof(label -> 'officialWorkResearch'::text) = 'object'::text) IS TRUE AND (((label -> 'officialWorkResearch'::text) ->> 'contentId'::text) = content_id::text) IS TRUE)`
- `k_content_candidate_labels_pkey` (p): `PRIMARY KEY (batch_id, content_id)`
- `k_content_candidate_labels_research_status_check` (c): `CHECK (research_status::text = ANY (ARRAY['EVIDENCE_NOT_CHECKED'::character varying, 'NO_OFFICIAL_MATCH_IN_DATASET'::character varying, 'OFFICIAL_CANDIDATE_REVIEW'::character varying, 'VERIFIED_EXISTING'::character varying]::text[]))`
- `k_content_candidate_labels_source_hash_check` (c): `CHECK (source_hash ~ '^[0-9a-f]{64}$'::text)`
- Index `k_content_candidate_labels_decision_idx`: `CREATE INDEX k_content_candidate_labels_decision_idx ON onmaru.k_content_candidate_labels USING btree (batch_id, decision, research_status, content_id)`
- Index `k_content_candidate_labels_pkey`: `CREATE UNIQUE INDEX k_content_candidate_labels_pkey ON onmaru.k_content_candidate_labels USING btree (batch_id, content_id)`

## onmaru.k_content_creative_parties

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| name | character varying (varchar) | NO |  |
| normalized_name | character varying (varchar) | NO |  |
| party_type | character varying (varchar) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_creative_parties_name_check` (c): `CHECK (btrim(name::text) <> ''::text)`
- `k_content_creative_parties_normalized_name_check` (c): `CHECK (btrim(normalized_name::text) <> ''::text)`
- `k_content_creative_parties_party_type_check` (c): `CHECK (party_type::text = ANY (ARRAY['PERSON'::character varying, 'GROUP'::character varying]::text[]))`
- `k_content_creative_parties_pkey` (p): `PRIMARY KEY (id)`
- `k_content_creative_parties_status_check` (c): `CHECK (status::text = ANY (ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- Index `k_content_creative_parties_pkey`: `CREATE UNIQUE INDEX k_content_creative_parties_pkey ON onmaru.k_content_creative_parties USING btree (id)`
- Index `k_content_party_candidate_idx`: `CREATE INDEX k_content_party_candidate_idx ON onmaru.k_content_creative_parties USING btree (normalized_name, party_type)`

## onmaru.k_content_credits

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| party_id | uuid (uuid) | NO |  |
| source_id | uuid (uuid) | NO |  |
| role | character varying (varchar) | NO |  |

- `k_content_credits_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_credits_k_content_id_party_id_role_source_id_key` (u): `UNIQUE (k_content_id, party_id, role, source_id)`
- `k_content_credits_party_id_fkey` (f): `FOREIGN KEY (party_id) REFERENCES onmaru.k_content_creative_parties(id)`
- `k_content_credits_pkey` (p): `PRIMARY KEY (id)`
- `k_content_credits_role_check` (c): `CHECK (role::text = ANY (ARRAY['ARTIST'::character varying, 'GROUP'::character varying, 'DIRECTOR'::character varying, 'CAST'::character varying, 'OTHER'::character varying]::text[]))`
- `k_content_credits_source_id_k_content_id_fkey` (f): `FOREIGN KEY (source_id, k_content_id) REFERENCES onmaru.k_content_metadata_sources(id, k_content_id)`
- Index `k_content_credits_k_content_id_party_id_role_source_id_key`: `CREATE UNIQUE INDEX k_content_credits_k_content_id_party_id_role_source_id_key ON onmaru.k_content_credits USING btree (k_content_id, party_id, role, source_id)`
- Index `k_content_credits_pkey`: `CREATE UNIQUE INDEX k_content_credits_pkey ON onmaru.k_content_credits USING btree (id)`

## onmaru.k_content_label_active

| Column | Type | Nullable | Default |
|---|---|---|---|
| singleton | boolean (bool) | NO | true |
| batch_id | uuid (uuid) | NO |  |
| activated_at | timestamp with time zone (timestamptz) | NO |  |

- `k_content_label_active_batch_id_fkey` (f): `FOREIGN KEY (batch_id) REFERENCES onmaru.k_content_label_batches(id)`
- `k_content_label_active_pkey` (p): `PRIMARY KEY (singleton)`
- `k_content_label_active_singleton_check` (c): `CHECK (singleton)`
- Index `k_content_label_active_pkey`: `CREATE UNIQUE INDEX k_content_label_active_pkey ON onmaru.k_content_label_active USING btree (singleton)`

## onmaru.k_content_label_batches

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| captured_at | timestamp with time zone (timestamptz) | NO |  |
| policy_version | character varying (varchar) | NO |  |
| expected_count | integer (int4) | NO |  |
| label_set_sha256 | character (bpchar) | NO |  |
| official_source_sha256 | character (bpchar) | YES |  |
| evidence_audit_sha256 | character (bpchar) | NO |  |
| place_summary_sha256 | character (bpchar) | NO |  |
| status | character varying (varchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| published_at | timestamp with time zone (timestamptz) | YES |  |
| official_work_sha256 | character (bpchar) | YES |  |

- `k_content_label_batches_evidence_audit_sha256_check` (c): `CHECK (evidence_audit_sha256 ~ '^[0-9a-f]{64}$'::text)`
- `k_content_label_batches_expected_count_check` (c): `CHECK (expected_count > 0)`
- `k_content_label_batches_label_set_sha256_check` (c): `CHECK (label_set_sha256 ~ '^[0-9a-f]{64}$'::text)`
- `k_content_label_batches_official_source_sha256_check` (c): `CHECK (official_source_sha256 ~ '^[0-9a-f]{64}$'::text)`
- `k_content_label_batches_official_work_sha256_check` (c): `CHECK (official_work_sha256 ~ '^[0-9a-f]{64}$'::text)`
- `k_content_label_batches_pkey` (p): `PRIMARY KEY (id)`
- `k_content_label_batches_place_summary_sha256_check` (c): `CHECK (place_summary_sha256 ~ '^[0-9a-f]{64}$'::text)`
- `k_content_label_batches_status_check` (c): `CHECK (status::text = ANY (ARRAY['STAGED'::character varying, 'PUBLISHED'::character varying]::text[]))`
- Index `k_content_label_batches_pkey`: `CREATE UNIQUE INDEX k_content_label_batches_pkey ON onmaru.k_content_label_batches USING btree (id)`

## onmaru.k_content_metadata_sources

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| canonical_url | text (text) | NO |  |
| source_type | character varying (varchar) | NO |  |
| title | text (text) | NO |  |
| publisher | character varying (varchar) | YES |  |
| excerpt | text (text) | YES |  |
| document_location | text (text) | YES |  |
| published_at | timestamp with time zone (timestamptz) | YES |  |
| observed_at | timestamp with time zone (timestamptz) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| search_provider | character varying (varchar) | YES |  |
| collection_run_id | uuid (uuid) | YES |  |
| verified_by | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| rule_version | character varying (varchar) | YES |  |
| model_version | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_metadata_sources_canonical_url_check` (c): `CHECK (canonical_url ~ '^https?://[^[:space:]]+$'::text)`
- `k_content_metadata_sources_check` (c): `CHECK (status::text <> 'VERIFIED'::text OR verified_by IS NOT NULL AND verified_at IS NOT NULL)`
- `k_content_metadata_sources_id_k_content_id_key` (u): `UNIQUE (id, k_content_id)`
- `k_content_metadata_sources_k_content_id_canonical_url_key` (u): `UNIQUE (k_content_id, canonical_url)`
- `k_content_metadata_sources_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_metadata_sources_pkey` (p): `PRIMARY KEY (id)`
- `k_content_metadata_sources_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying, 'WITHDRAWN'::character varying]::text[]))`
- `k_content_metadata_sources_title_check` (c): `CHECK (btrim(title) <> ''::text)`
- Index `k_content_metadata_sources_id_k_content_id_key`: `CREATE UNIQUE INDEX k_content_metadata_sources_id_k_content_id_key ON onmaru.k_content_metadata_sources USING btree (id, k_content_id)`
- Index `k_content_metadata_sources_k_content_id_canonical_url_key`: `CREATE UNIQUE INDEX k_content_metadata_sources_k_content_id_canonical_url_key ON onmaru.k_content_metadata_sources USING btree (k_content_id, canonical_url)`
- Index `k_content_metadata_sources_pkey`: `CREATE UNIQUE INDEX k_content_metadata_sources_pkey ON onmaru.k_content_metadata_sources USING btree (id)`

## onmaru.k_content_party_aliases

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| party_id | uuid (uuid) | NO |  |
| alias_text | character varying (varchar) | NO |  |
| normalized_alias | character varying (varchar) | NO |  |

- `k_content_party_aliases_party_id_fkey` (f): `FOREIGN KEY (party_id) REFERENCES onmaru.k_content_creative_parties(id)`
- `k_content_party_aliases_party_id_normalized_alias_key` (u): `UNIQUE (party_id, normalized_alias)`
- `k_content_party_aliases_pkey` (p): `PRIMARY KEY (id)`
- Index `k_content_party_alias_lookup_idx`: `CREATE INDEX k_content_party_alias_lookup_idx ON onmaru.k_content_party_aliases USING btree (normalized_alias)`
- Index `k_content_party_aliases_party_id_normalized_alias_key`: `CREATE UNIQUE INDEX k_content_party_aliases_party_id_normalized_alias_key ON onmaru.k_content_party_aliases USING btree (party_id, normalized_alias)`
- Index `k_content_party_aliases_pkey`: `CREATE UNIQUE INDEX k_content_party_aliases_pkey ON onmaru.k_content_party_aliases USING btree (id)`

## onmaru.k_content_place_relations

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| relation_type | character varying (varchar) | NO | 'FILMING_LOCATION'::character varying |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| confidence | numeric (numeric) | YES |  |
| verified_by | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| rule_version | character varying (varchar) | YES |  |
| model_version | character varying (varchar) | YES |  |
| review_reason | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_place_relations_check` (c): `CHECK ((status::text <> ALL (ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying]::text[])) OR verified_by IS NOT NULL AND verified_at IS NOT NULL)`
- `k_content_place_relations_confidence_check` (c): `CHECK (confidence >= 0::numeric AND confidence <= 1::numeric)`
- `k_content_place_relations_id_k_content_id_key` (u): `UNIQUE (id, k_content_id)`
- `k_content_place_relations_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_place_relations_pkey` (p): `PRIMARY KEY (id)`
- `k_content_place_relations_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `k_content_place_relations_place_id_k_content_id_relation_ty_key` (u): `UNIQUE (place_id, k_content_id, relation_type)`
- `k_content_place_relations_relation_type_check` (c): `CHECK (relation_type::text = 'FILMING_LOCATION'::text)`
- `k_content_place_relations_status_check` (c): `CHECK (status::text = ANY (ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- Index `k_content_place_relations_id_k_content_id_key`: `CREATE UNIQUE INDEX k_content_place_relations_id_k_content_id_key ON onmaru.k_content_place_relations USING btree (id, k_content_id)`
- Index `k_content_place_relations_pkey`: `CREATE UNIQUE INDEX k_content_place_relations_pkey ON onmaru.k_content_place_relations USING btree (id)`
- Index `k_content_place_relations_place_id_k_content_id_relation_ty_key`: `CREATE UNIQUE INDEX k_content_place_relations_place_id_k_content_id_relation_ty_key ON onmaru.k_content_place_relations USING btree (place_id, k_content_id, relation_type)`
- Index `k_content_relations_place_public_idx`: `CREATE INDEX k_content_relations_place_public_idx ON onmaru.k_content_place_relations USING btree (place_id, status, k_content_id, id)`
- Index `k_content_relations_work_public_idx`: `CREATE INDEX k_content_relations_work_public_idx ON onmaru.k_content_place_relations USING btree (k_content_id, status, place_id, id)`

## onmaru.k_content_public_relations

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | YES |  |
| place_id | uuid (uuid) | YES |  |
| k_content_id | uuid (uuid) | YES |  |
| relation_type | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |


## onmaru.k_content_relation_evidence

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| relation_id | uuid (uuid) | NO |  |
| canonical_url | text (text) | NO |  |
| source_type | character varying (varchar) | NO |  |
| title | text (text) | NO |  |
| publisher | character varying (varchar) | YES |  |
| filming_excerpt | text (text) | NO |  |
| document_location | text (text) | YES |  |
| published_at | timestamp with time zone (timestamptz) | YES |  |
| observed_at | timestamp with time zone (timestamptz) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| search_provider | character varying (varchar) | YES |  |
| collection_run_id | uuid (uuid) | YES |  |
| verified_by | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| rule_version | character varying (varchar) | YES |  |
| model_version | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_relation_evidence_canonical_url_check` (c): `CHECK (canonical_url ~ '^https?://[^[:space:]]+$'::text)`
- `k_content_relation_evidence_check` (c): `CHECK (status::text <> 'VERIFIED'::text OR verified_by IS NOT NULL AND verified_at IS NOT NULL)`
- `k_content_relation_evidence_filming_excerpt_check` (c): `CHECK (btrim(filming_excerpt) <> ''::text)`
- `k_content_relation_evidence_id_relation_id_key` (u): `UNIQUE (id, relation_id)`
- `k_content_relation_evidence_pkey` (p): `PRIMARY KEY (id)`
- `k_content_relation_evidence_relation_id_canonical_url_key` (u): `UNIQUE (relation_id, canonical_url)`
- `k_content_relation_evidence_relation_id_fkey` (f): `FOREIGN KEY (relation_id) REFERENCES onmaru.k_content_place_relations(id)`
- `k_content_relation_evidence_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying, 'WITHDRAWN'::character varying]::text[]))`
- `k_content_relation_evidence_title_check` (c): `CHECK (btrim(title) <> ''::text)`
- Index `k_content_evidence_valid_idx`: `CREATE INDEX k_content_evidence_valid_idx ON onmaru.k_content_relation_evidence USING btree (relation_id, id) WHERE ((status)::text = 'VERIFIED'::text)`
- Index `k_content_relation_evidence_id_relation_id_key`: `CREATE UNIQUE INDEX k_content_relation_evidence_id_relation_id_key ON onmaru.k_content_relation_evidence USING btree (id, relation_id)`
- Index `k_content_relation_evidence_pkey`: `CREATE UNIQUE INDEX k_content_relation_evidence_pkey ON onmaru.k_content_relation_evidence USING btree (id)`
- Index `k_content_relation_evidence_relation_id_canonical_url_key`: `CREATE UNIQUE INDEX k_content_relation_evidence_relation_id_canonical_url_key ON onmaru.k_content_relation_evidence USING btree (relation_id, canonical_url)`

## onmaru.k_content_relation_summary_points

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| relation_id | uuid (uuid) | NO |  |
| position | smallint (int2) | NO |  |
| summary_text | character varying (varchar) | NO |  |
| evidence_id | uuid (uuid) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| generated_at | timestamp with time zone (timestamptz) | YES |  |
| prompt_version | character varying (varchar) | YES |  |
| source_fingerprint | character varying (varchar) | YES |  |
| edited_by | character varying (varchar) | YES |  |

- `k_content_relation_summary_points_evidence_id_relation_id_fkey` (f): `FOREIGN KEY (evidence_id, relation_id) REFERENCES onmaru.k_content_relation_evidence(id, relation_id)`
- `k_content_relation_summary_points_pkey` (p): `PRIMARY KEY (id)`
- `k_content_relation_summary_points_position_check` (c): `CHECK ("position" >= 1 AND "position" <= 3)`
- `k_content_relation_summary_points_relation_id_position_key` (u): `UNIQUE (relation_id, "position")`
- `k_content_relation_summary_points_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- Index `k_content_relation_summary_points_pkey`: `CREATE UNIQUE INDEX k_content_relation_summary_points_pkey ON onmaru.k_content_relation_summary_points USING btree (id)`
- Index `k_content_relation_summary_points_relation_id_position_key`: `CREATE UNIQUE INDEX k_content_relation_summary_points_relation_id_position_key ON onmaru.k_content_relation_summary_points USING btree (relation_id, "position")`

## onmaru.k_content_relation_tags

| Column | Type | Nullable | Default |
|---|---|---|---|
| relation_id | uuid (uuid) | NO |  |
| tag_id | uuid (uuid) | NO |  |
| scope | character varying (varchar) | NO | 'RELATION_TAG'::character varying |
| evidence_id | uuid (uuid) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |

- `k_content_relation_tags_evidence_id_relation_id_fkey` (f): `FOREIGN KEY (evidence_id, relation_id) REFERENCES onmaru.k_content_relation_evidence(id, relation_id)`
- `k_content_relation_tags_pkey` (p): `PRIMARY KEY (relation_id, tag_id)`
- `k_content_relation_tags_relation_id_fkey` (f): `FOREIGN KEY (relation_id) REFERENCES onmaru.k_content_place_relations(id)`
- `k_content_relation_tags_scope_check` (c): `CHECK (scope::text = 'RELATION_TAG'::text)`
- `k_content_relation_tags_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- `k_content_relation_tags_tag_id_scope_fkey` (f): `FOREIGN KEY (tag_id, scope) REFERENCES onmaru.k_content_tags(id, scope)`
- Index `k_content_relation_tags_pkey`: `CREATE UNIQUE INDEX k_content_relation_tags_pkey ON onmaru.k_content_relation_tags USING btree (relation_id, tag_id)`

## onmaru.k_content_research_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| job_id | uuid (uuid) | NO |  |
| event_type | character varying (varchar) | NO |  |
| actor | character varying (varchar) | NO |  |
| detail_code | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_research_events_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.k_content_research_jobs(id)`
- `k_content_research_events_pkey` (p): `PRIMARY KEY (id)`
- Index `k_content_research_events_pkey`: `CREATE UNIQUE INDEX k_content_research_events_pkey ON onmaru.k_content_research_events USING btree (id)`

## onmaru.k_content_research_evidence

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| job_id | uuid (uuid) | NO |  |
| canonical_url | text (text) | NO |  |
| title | text (text) | NO |  |
| publisher | character varying (varchar) | YES |  |
| excerpt | character varying (varchar) | NO |  |
| observed_at | timestamp with time zone (timestamptz) | NO | now() |
| source_verified_at | timestamp with time zone (timestamptz) | YES |  |
| source_verified_by | character varying (varchar) | YES |  |

- `k_content_research_evidence_canonical_url_check` (c): `CHECK (canonical_url ~ '^https?://[^[:space:]]+$'::text)`
- `k_content_research_evidence_excerpt_check` (c): `CHECK (btrim(excerpt::text) <> ''::text)`
- `k_content_research_evidence_job_id_canonical_url_key` (u): `UNIQUE (job_id, canonical_url)`
- `k_content_research_evidence_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.k_content_research_jobs(id)`
- `k_content_research_evidence_job_id_id_key` (u): `UNIQUE (job_id, id)`
- `k_content_research_evidence_pkey` (p): `PRIMARY KEY (id)`
- `k_content_research_evidence_source_verified_ck` (c): `CHECK ((source_verified_at IS NULL) = (source_verified_by IS NULL))`
- `k_content_research_evidence_title_check` (c): `CHECK (btrim(title) <> ''::text)`
- Index `k_content_research_evidence_job_id_canonical_url_key`: `CREATE UNIQUE INDEX k_content_research_evidence_job_id_canonical_url_key ON onmaru.k_content_research_evidence USING btree (job_id, canonical_url)`
- Index `k_content_research_evidence_job_id_id_key`: `CREATE UNIQUE INDEX k_content_research_evidence_job_id_id_key ON onmaru.k_content_research_evidence USING btree (job_id, id)`
- Index `k_content_research_evidence_pkey`: `CREATE UNIQUE INDEX k_content_research_evidence_pkey ON onmaru.k_content_research_evidence USING btree (id)`

## onmaru.k_content_research_jobs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| reason | character varying (varchar) | NO |  |
| source_fingerprint | character varying (varchar) | NO |  |
| input_json | jsonb (jsonb) | NO | '{}'::jsonb |
| status | character varying (varchar) | NO | 'QUEUED'::character varying |
| attempts | integer (int4) | NO | 0 |
| requeue_epoch | integer (int4) | NO | 0 |
| max_attempts | integer (int4) | NO | 5 |
| available_at | timestamp with time zone (timestamptz) | NO | now() |
| lease_owner | character varying (varchar) | YES |  |
| lease_token_hash | character (bpchar) | YES |  |
| lease_expires_at | timestamp with time zone (timestamptz) | YES |  |
| result_status | character varying (varchar) | YES |  |
| result_json | jsonb (jsonb) | YES |  |
| completed_at | timestamp with time zone (timestamptz) | YES |  |
| last_failure_code | character varying (varchar) | YES |  |
| last_idempotency_key | character varying (varchar) | YES |  |
| last_request_hash | character (bpchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |
| schema_version | character varying (varchar) | YES |  |
| prompt_version | character varying (varchar) | YES |  |
| model_version | character varying (varchar) | YES |  |

- `k_content_research_jobs_attempts_check` (c): `CHECK (attempts >= 0)`
- `k_content_research_jobs_check` (c): `CHECK ((status::text = 'LEASED'::text) = (lease_owner IS NOT NULL AND lease_token_hash IS NOT NULL AND lease_expires_at IS NOT NULL))`
- `k_content_research_jobs_max_attempts_check` (c): `CHECK (max_attempts >= 1 AND max_attempts <= 20)`
- `k_content_research_jobs_pkey` (p): `PRIMARY KEY (id)`
- `k_content_research_jobs_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `k_content_research_jobs_place_id_reason_source_fingerprint_key` (u): `UNIQUE (place_id, reason, source_fingerprint)`
- `k_content_research_jobs_requeue_epoch_check` (c): `CHECK (requeue_epoch >= 0)`
- `k_content_research_jobs_result_status_check` (c): `CHECK (result_status::text = ANY (ARRAY['MATCH'::character varying, 'NO_MATCH'::character varying, 'UNCERTAIN'::character varying]::text[]))`
- `k_content_research_jobs_status_check` (c): `CHECK (status::text = ANY (ARRAY['QUEUED'::character varying, 'LEASED'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying, 'QUARANTINED'::character varying]::text[]))`
- Index `k_content_research_jobs_pkey`: `CREATE UNIQUE INDEX k_content_research_jobs_pkey ON onmaru.k_content_research_jobs USING btree (id)`
- Index `k_content_research_jobs_place_id_reason_source_fingerprint_key`: `CREATE UNIQUE INDEX k_content_research_jobs_place_id_reason_source_fingerprint_key ON onmaru.k_content_research_jobs USING btree (place_id, reason, source_fingerprint)`
- Index `k_content_research_jobs_ready_idx`: `CREATE INDEX k_content_research_jobs_ready_idx ON onmaru.k_content_research_jobs USING btree (available_at, created_at, id) WHERE ((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'LEASED'::character varying])::text[]))`

## onmaru.k_content_research_receipts

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| job_id | uuid (uuid) | NO |  |
| idempotency_key | character varying (varchar) | NO |  |
| request_hash | character (bpchar) | NO |  |
| outcome | character varying (varchar) | NO |  |
| worker_id | character varying (varchar) | NO |  |
| lease_token_hash | character (bpchar) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_research_receipts_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.k_content_research_jobs(id)`
- `k_content_research_receipts_job_id_idempotency_key_key` (u): `UNIQUE (job_id, idempotency_key)`
- `k_content_research_receipts_outcome_check` (c): `CHECK (outcome::text = ANY (ARRAY['QUEUED'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying, 'QUARANTINED'::character varying]::text[]))`
- `k_content_research_receipts_pkey` (p): `PRIMARY KEY (id)`
- Index `k_content_research_receipts_job_id_idempotency_key_key`: `CREATE UNIQUE INDEX k_content_research_receipts_job_id_idempotency_key_key ON onmaru.k_content_research_receipts USING btree (job_id, idempotency_key)`
- Index `k_content_research_receipts_pkey`: `CREATE UNIQUE INDEX k_content_research_receipts_pkey ON onmaru.k_content_research_receipts USING btree (id)`

## onmaru.k_content_research_runs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| job_id | uuid (uuid) | NO |  |
| requeue_epoch | integer (int4) | NO |  |
| attempt | integer (int4) | NO |  |
| worker_id | character varying (varchar) | NO |  |
| started_at | timestamp with time zone (timestamptz) | NO | now() |
| finished_at | timestamp with time zone (timestamptz) | YES |  |
| outcome | character varying (varchar) | YES |  |
| failure_code | character varying (varchar) | YES |  |

- `k_content_research_runs_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.k_content_research_jobs(id)`
- `k_content_research_runs_job_id_requeue_epoch_attempt_key` (u): `UNIQUE (job_id, requeue_epoch, attempt)`
- `k_content_research_runs_outcome_check` (c): `CHECK (outcome::text = ANY (ARRAY['SUCCEEDED'::character varying, 'FAILED'::character varying, 'RETRY'::character varying, 'QUARANTINED'::character varying, 'EXPIRED'::character varying]::text[]))`
- `k_content_research_runs_pkey` (p): `PRIMARY KEY (id)`
- Index `k_content_research_runs_job_id_requeue_epoch_attempt_key`: `CREATE UNIQUE INDEX k_content_research_runs_job_id_requeue_epoch_attempt_key ON onmaru.k_content_research_runs USING btree (job_id, requeue_epoch, attempt)`
- Index `k_content_research_runs_pkey`: `CREATE UNIQUE INDEX k_content_research_runs_pkey ON onmaru.k_content_research_runs USING btree (id)`

## onmaru.k_content_tag_aliases

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| tag_id | uuid (uuid) | NO |  |
| scope | character varying (varchar) | NO |  |
| group_code | character varying (varchar) | NO |  |
| alias_text | character varying (varchar) | NO |  |
| normalized_alias | character varying (varchar) | NO |  |

- `k_content_tag_aliases_pkey` (p): `PRIMARY KEY (id)`
- `k_content_tag_aliases_scope_group_code_normalized_alias_key` (u): `UNIQUE (scope, group_code, normalized_alias)`
- `k_content_tag_aliases_tag_id_fkey` (f): `FOREIGN KEY (tag_id) REFERENCES onmaru.k_content_tags(id)`
- `k_content_tag_aliases_tag_id_scope_group_code_fkey` (f): `FOREIGN KEY (tag_id, scope, group_code) REFERENCES onmaru.k_content_tags(id, scope, group_code)`
- Index `k_content_tag_aliases_pkey`: `CREATE UNIQUE INDEX k_content_tag_aliases_pkey ON onmaru.k_content_tag_aliases USING btree (id)`
- Index `k_content_tag_aliases_scope_group_code_normalized_alias_key`: `CREATE UNIQUE INDEX k_content_tag_aliases_scope_group_code_normalized_alias_key ON onmaru.k_content_tag_aliases USING btree (scope, group_code, normalized_alias)`

## onmaru.k_content_tag_candidates

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| scope | character varying (varchar) | NO |  |
| k_content_id | uuid (uuid) | YES |  |
| relation_id | uuid (uuid) | YES |  |
| source_id | uuid (uuid) | YES |  |
| evidence_id | uuid (uuid) | YES |  |
| raw_label | character varying (varchar) | NO |  |
| normalized_label | character varying (varchar) | NO |  |
| group_hint | character varying (varchar) | NO |  |
| supporting_quote | text (text) | NO |  |
| extraction_run_id | uuid (uuid) | YES |  |
| model_version | character varying (varchar) | YES |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| resolved_tag_id | uuid (uuid) | YES |  |
| reviewed_by | character varying (varchar) | YES |  |
| reviewed_at | timestamp with time zone (timestamptz) | YES |  |

- `k_content_tag_candidates_check` (c): `CHECK (scope::text = 'WORK_TAG'::text AND k_content_id IS NOT NULL AND source_id IS NOT NULL AND relation_id IS NULL AND evidence_id IS NULL OR scope::text = 'RELATION_TAG'::text AND relation_id IS NOT NULL AND evidence_id IS NOT NULL AND k_content_id IS NULL AND source_id IS NULL)`
- `k_content_tag_candidates_evidence_id_relation_id_fkey` (f): `FOREIGN KEY (evidence_id, relation_id) REFERENCES onmaru.k_content_relation_evidence(id, relation_id)`
- `k_content_tag_candidates_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_tag_candidates_pkey` (p): `PRIMARY KEY (id)`
- `k_content_tag_candidates_relation_id_fkey` (f): `FOREIGN KEY (relation_id) REFERENCES onmaru.k_content_place_relations(id)`
- `k_content_tag_candidates_resolved_tag_id_fkey` (f): `FOREIGN KEY (resolved_tag_id) REFERENCES onmaru.k_content_tags(id)`
- `k_content_tag_candidates_scope_check` (c): `CHECK (scope::text = ANY (ARRAY['WORK_TAG'::character varying, 'RELATION_TAG'::character varying]::text[]))`
- `k_content_tag_candidates_source_id_k_content_id_fkey` (f): `FOREIGN KEY (source_id, k_content_id) REFERENCES onmaru.k_content_metadata_sources(id, k_content_id)`
- `k_content_tag_candidates_status_check` (c): `CHECK (status::text = ANY (ARRAY['REVIEW_REQUIRED'::character varying, 'VERIFIED'::character varying, 'REJECTED'::character varying]::text[]))`
- Index `k_content_relation_tag_candidate_uq`: `CREATE UNIQUE INDEX k_content_relation_tag_candidate_uq ON onmaru.k_content_tag_candidates USING btree (relation_id, evidence_id, normalized_label) WHERE ((scope)::text = 'RELATION_TAG'::text)`
- Index `k_content_tag_candidates_pkey`: `CREATE UNIQUE INDEX k_content_tag_candidates_pkey ON onmaru.k_content_tag_candidates USING btree (id)`
- Index `k_content_work_tag_candidate_uq`: `CREATE UNIQUE INDEX k_content_work_tag_candidate_uq ON onmaru.k_content_tag_candidates USING btree (k_content_id, source_id, normalized_label) WHERE ((scope)::text = 'WORK_TAG'::text)`

## onmaru.k_content_tags

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| code | character varying (varchar) | NO |  |
| scope | character varying (varchar) | NO |  |
| group_code | character varying (varchar) | NO |  |
| label_ko | character varying (varchar) | NO |  |
| label_en | character varying (varchar) | YES |  |
| active | boolean (bool) | NO | false |
| policy_version | character varying (varchar) | NO |  |

- `k_content_tags_check` (c): `CHECK (scope::text = 'WORK_TAG'::text AND (group_code::text = ANY (ARRAY['WORK_GENRE'::character varying, 'WORK_THEME'::character varying]::text[])) OR scope::text = 'RELATION_TAG'::text AND group_code::text = 'RELATION_CONTEXT'::text)`
- `k_content_tags_code_key` (u): `UNIQUE (code)`
- `k_content_tags_group_code_check` (c): `CHECK (group_code::text = ANY (ARRAY['WORK_GENRE'::character varying, 'WORK_THEME'::character varying, 'RELATION_CONTEXT'::character varying]::text[]))`
- `k_content_tags_id_scope_group_code_key` (u): `UNIQUE (id, scope, group_code)`
- `k_content_tags_id_scope_key` (u): `UNIQUE (id, scope)`
- `k_content_tags_pkey` (p): `PRIMARY KEY (id)`
- `k_content_tags_scope_check` (c): `CHECK (scope::text = ANY (ARRAY['WORK_TAG'::character varying, 'RELATION_TAG'::character varying]::text[]))`
- Index `k_content_tags_code_key`: `CREATE UNIQUE INDEX k_content_tags_code_key ON onmaru.k_content_tags USING btree (code)`
- Index `k_content_tags_id_scope_group_code_key`: `CREATE UNIQUE INDEX k_content_tags_id_scope_group_code_key ON onmaru.k_content_tags USING btree (id, scope, group_code)`
- Index `k_content_tags_id_scope_key`: `CREATE UNIQUE INDEX k_content_tags_id_scope_key ON onmaru.k_content_tags USING btree (id, scope)`
- Index `k_content_tags_pkey`: `CREATE UNIQUE INDEX k_content_tags_pkey ON onmaru.k_content_tags USING btree (id)`

## onmaru.k_content_units

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| unit_type | character varying (varchar) | NO |  |
| unit_key | character varying (varchar) | NO |  |
| title | character varying (varchar) | YES |  |

- `k_content_units_id_k_content_id_key` (u): `UNIQUE (id, k_content_id)`
- `k_content_units_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_units_k_content_id_unit_type_unit_key_key` (u): `UNIQUE (k_content_id, unit_type, unit_key)`
- `k_content_units_pkey` (p): `PRIMARY KEY (id)`
- `k_content_units_unit_key_check` (c): `CHECK (btrim(unit_key::text) <> ''::text)`
- `k_content_units_unit_type_check` (c): `CHECK (unit_type::text = ANY (ARRAY['SEASON'::character varying, 'EPISODE'::character varying, 'VERSION'::character varying, 'SPECIAL'::character varying]::text[]))`
- Index `k_content_units_id_k_content_id_key`: `CREATE UNIQUE INDEX k_content_units_id_k_content_id_key ON onmaru.k_content_units USING btree (id, k_content_id)`
- Index `k_content_units_k_content_id_unit_type_unit_key_key`: `CREATE UNIQUE INDEX k_content_units_k_content_id_unit_type_unit_key_key ON onmaru.k_content_units USING btree (k_content_id, unit_type, unit_key)`
- Index `k_content_units_pkey`: `CREATE UNIQUE INDEX k_content_units_pkey ON onmaru.k_content_units USING btree (id)`

## onmaru.k_content_validation_audit

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| validation_run_id | uuid (uuid) | NO |  |
| review_id | uuid (uuid) | YES |  |
| action | character varying (varchar) | NO |  |
| actor | character varying (varchar) | NO |  |
| detail_code | character varying (varchar) | YES |  |
| recorded_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_validation_audit_pkey` (p): `PRIMARY KEY (id)`
- `k_content_validation_audit_review_id_fkey` (f): `FOREIGN KEY (review_id) REFERENCES onmaru.k_content_validation_reviews(id)`
- `k_content_validation_audit_validation_run_id_fkey` (f): `FOREIGN KEY (validation_run_id) REFERENCES onmaru.k_content_validation_runs(id)`
- Index `k_content_validation_audit_pkey`: `CREATE UNIQUE INDEX k_content_validation_audit_pkey ON onmaru.k_content_validation_audit USING btree (id)`
- Index `k_content_validation_audit_run_idx`: `CREATE INDEX k_content_validation_audit_run_idx ON onmaru.k_content_validation_audit USING btree (validation_run_id, recorded_at)`

## onmaru.k_content_validation_reviews

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| validation_run_id | uuid (uuid) | NO |  |
| candidate_index | integer (int4) | NO |  |
| relation_id | uuid (uuid) | YES |  |
| reason_code | character varying (varchar) | NO |  |
| candidate_json | jsonb (jsonb) | NO |  |
| state | character varying (varchar) | NO | 'OPEN'::character varying |
| reviewed_by | character varying (varchar) | YES |  |
| reviewed_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_validation_reviews_candidate_index_check` (c): `CHECK (candidate_index >= 0)`
- `k_content_validation_reviews_check` (c): `CHECK ((state::text = 'OPEN'::text) = (reviewed_by IS NULL AND reviewed_at IS NULL))`
- `k_content_validation_reviews_pkey` (p): `PRIMARY KEY (id)`
- `k_content_validation_reviews_relation_id_fkey` (f): `FOREIGN KEY (relation_id) REFERENCES onmaru.k_content_place_relations(id)`
- `k_content_validation_reviews_state_check` (c): `CHECK (state::text = ANY (ARRAY['OPEN'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying]::text[]))`
- `k_content_validation_reviews_validation_run_id_fkey` (f): `FOREIGN KEY (validation_run_id) REFERENCES onmaru.k_content_validation_runs(id)`
- Index `k_content_validation_reviews_open_idx`: `CREATE INDEX k_content_validation_reviews_open_idx ON onmaru.k_content_validation_reviews USING btree (created_at, id) WHERE ((state)::text = 'OPEN'::text)`
- Index `k_content_validation_reviews_pkey`: `CREATE UNIQUE INDEX k_content_validation_reviews_pkey ON onmaru.k_content_validation_reviews USING btree (id)`

## onmaru.k_content_validation_runs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| job_id | uuid (uuid) | NO |  |
| requeue_epoch | integer (int4) | NO |  |
| input_fingerprint | character (bpchar) | NO |  |
| source_fingerprint | character varying (varchar) | NO |  |
| schema_version | character varying (varchar) | NO |  |
| prompt_version | character varying (varchar) | NO |  |
| model_version | character varying (varchar) | NO |  |
| rule_version | character varying (varchar) | NO |  |
| status | character varying (varchar) | NO |  |
| candidate_count | integer (int4) | NO |  |
| validated_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_content_validation_runs_candidate_count_check` (c): `CHECK (candidate_count >= 0)`
- `k_content_validation_runs_job_id_fkey` (f): `FOREIGN KEY (job_id) REFERENCES onmaru.k_content_research_jobs(id)`
- `k_content_validation_runs_job_id_requeue_epoch_key` (u): `UNIQUE (job_id, requeue_epoch)`
- `k_content_validation_runs_pkey` (p): `PRIMARY KEY (id)`
- `k_content_validation_runs_requeue_epoch_check` (c): `CHECK (requeue_epoch >= 0)`
- `k_content_validation_runs_status_check` (c): `CHECK (status::text = ANY (ARRAY['AUTO_VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying, 'NO_MATCH'::character varying]::text[]))`
- Index `k_content_validation_runs_fingerprint_idx`: `CREATE INDEX k_content_validation_runs_fingerprint_idx ON onmaru.k_content_validation_runs USING btree (input_fingerprint)`
- Index `k_content_validation_runs_job_id_requeue_epoch_key`: `CREATE UNIQUE INDEX k_content_validation_runs_job_id_requeue_epoch_key ON onmaru.k_content_validation_runs USING btree (job_id, requeue_epoch)`
- Index `k_content_validation_runs_pkey`: `CREATE UNIQUE INDEX k_content_validation_runs_pkey ON onmaru.k_content_validation_runs USING btree (id)`

## onmaru.k_content_work_summary_points

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| k_content_id | uuid (uuid) | NO |  |
| position | smallint (int2) | NO |  |
| summary_text | character varying (varchar) | NO |  |
| source_id | uuid (uuid) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| generated_at | timestamp with time zone (timestamptz) | YES |  |
| prompt_version | character varying (varchar) | YES |  |
| source_fingerprint | character varying (varchar) | YES |  |
| edited_by | character varying (varchar) | YES |  |

- `k_content_work_summary_points_k_content_id_position_key` (u): `UNIQUE (k_content_id, "position")`
- `k_content_work_summary_points_pkey` (p): `PRIMARY KEY (id)`
- `k_content_work_summary_points_position_check` (c): `CHECK ("position" >= 1 AND "position" <= 3)`
- `k_content_work_summary_points_source_id_k_content_id_fkey` (f): `FOREIGN KEY (source_id, k_content_id) REFERENCES onmaru.k_content_metadata_sources(id, k_content_id)`
- `k_content_work_summary_points_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- Index `k_content_work_summary_points_k_content_id_position_key`: `CREATE UNIQUE INDEX k_content_work_summary_points_k_content_id_position_key ON onmaru.k_content_work_summary_points USING btree (k_content_id, "position")`
- Index `k_content_work_summary_points_pkey`: `CREATE UNIQUE INDEX k_content_work_summary_points_pkey ON onmaru.k_content_work_summary_points USING btree (id)`

## onmaru.k_content_work_tags

| Column | Type | Nullable | Default |
|---|---|---|---|
| k_content_id | uuid (uuid) | NO |  |
| tag_id | uuid (uuid) | NO |  |
| scope | character varying (varchar) | NO | 'WORK_TAG'::character varying |
| source_id | uuid (uuid) | NO |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |

- `k_content_work_tags_k_content_id_fkey` (f): `FOREIGN KEY (k_content_id) REFERENCES onmaru.k_contents(id)`
- `k_content_work_tags_pkey` (p): `PRIMARY KEY (k_content_id, tag_id)`
- `k_content_work_tags_scope_check` (c): `CHECK (scope::text = 'WORK_TAG'::text)`
- `k_content_work_tags_source_id_k_content_id_fkey` (f): `FOREIGN KEY (source_id, k_content_id) REFERENCES onmaru.k_content_metadata_sources(id, k_content_id)`
- `k_content_work_tags_status_check` (c): `CHECK (status::text = ANY (ARRAY['VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- `k_content_work_tags_tag_id_scope_fkey` (f): `FOREIGN KEY (tag_id, scope) REFERENCES onmaru.k_content_tags(id, scope)`
- Index `k_content_work_tags_pkey`: `CREATE UNIQUE INDEX k_content_work_tags_pkey ON onmaru.k_content_work_tags USING btree (k_content_id, tag_id)`

## onmaru.k_contents

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| title | character varying (varchar) | NO |  |
| normalized_title | character varying (varchar) | NO |  |
| work_type | character varying (varchar) | NO |  |
| release_year | smallint (int2) | YES |  |
| season_key | character varying (varchar) | YES |  |
| status | character varying (varchar) | NO | 'REVIEW_REQUIRED'::character varying |
| verified_by | character varying (varchar) | YES |  |
| verified_at | timestamp with time zone (timestamptz) | YES |  |
| rule_version | character varying (varchar) | YES |  |
| model_version | character varying (varchar) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `k_contents_check` (c): `CHECK ((status::text <> ALL (ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying]::text[])) OR verified_by IS NOT NULL AND verified_at IS NOT NULL)`
- `k_contents_id_work_type_key` (u): `UNIQUE (id, work_type)`
- `k_contents_normalized_title_check` (c): `CHECK (btrim(normalized_title::text) <> ''::text)`
- `k_contents_pkey` (p): `PRIMARY KEY (id)`
- `k_contents_release_year_check` (c): `CHECK (release_year >= 1895 AND release_year <= 2200)`
- `k_contents_status_check` (c): `CHECK (status::text = ANY (ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying, 'REVIEW_REQUIRED'::character varying, 'REJECTED'::character varying, 'STALE'::character varying]::text[]))`
- `k_contents_title_check` (c): `CHECK (btrim(title::text) <> ''::text)`
- `k_contents_work_type_check` (c): `CHECK (work_type::text = ANY (ARRAY['DRAMA'::character varying, 'MOVIE'::character varying, 'VARIETY'::character varying, 'MUSIC_VIDEO'::character varying]::text[]))`
- Index `k_contents_id_work_type_key`: `CREATE UNIQUE INDEX k_contents_id_work_type_key ON onmaru.k_contents USING btree (id, work_type)`
- Index `k_contents_identity_candidates_idx`: `CREATE INDEX k_contents_identity_candidates_idx ON onmaru.k_contents USING btree (work_type, normalized_title, release_year, season_key)`
- Index `k_contents_pkey`: `CREATE UNIQUE INDEX k_contents_pkey ON onmaru.k_contents USING btree (id)`

## onmaru.map_place_category_projection

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| canonical_category | character varying (varchar) | NO |  |

- `map_place_category_projection_category_ck` (c): `CHECK (btrim(canonical_category::text) <> ''::text)`
- `map_place_category_projection_pkey` (p): `PRIMARY KEY (revision_id, place_id, canonical_category)`
- `map_place_category_projection_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `map_place_category_projection_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id) ON DELETE CASCADE`
- Index `map_place_category_projection_category_idx`: `CREATE INDEX map_place_category_projection_category_idx ON onmaru.map_place_category_projection USING btree (revision_id, canonical_category, place_id)`
- Index `map_place_category_projection_pkey`: `CREATE UNIQUE INDEX map_place_category_projection_pkey ON onmaru.map_place_category_projection USING btree (revision_id, place_id, canonical_category)`

## onmaru.map_place_read_projection

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| public_id | character varying (varchar) | NO |  |
| name | character varying (varchar) | NO |  |
| normalized_name | character varying (varchar) | NO |  |
| status | USER-DEFINED (catalog_place_status) | NO |  |
| location_geom | USER-DEFINED (geometry) | NO |  |
| sido_code | character varying (varchar) | YES |  |
| sigungu_code | character varying (varchar) | YES |  |
| eupmyeondong_code | character varying (varchar) | YES |  |
| display_category | character varying (varchar) | NO |  |
| thumbnail_url | text (text) | YES |  |
| summary | text (text) | YES |  |
| sort_key | character varying (varchar) | NO |  |

- `map_place_read_projection_category_ck` (c): `CHECK (btrim(display_category::text) <> ''::text)`
- `map_place_read_projection_location_srid_ck` (c): `CHECK (st_srid(location_geom) = 4326)`
- `map_place_read_projection_name_ck` (c): `CHECK (btrim(name::text) <> ''::text)`
- `map_place_read_projection_normalized_name_ck` (c): `CHECK (btrim(normalized_name::text) <> ''::text)`
- `map_place_read_projection_pkey` (p): `PRIMARY KEY (revision_id, place_id)`
- `map_place_read_projection_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `map_place_read_projection_public_id_uq` (u): `UNIQUE (revision_id, public_id)`
- `map_place_read_projection_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id) ON DELETE CASCADE`
- `map_place_read_projection_sort_key_ck` (c): `CHECK (btrim(sort_key::text) <> ''::text)`
- Index `map_place_read_projection_active_location_gix`: `CREATE INDEX map_place_read_projection_active_location_gix ON onmaru.map_place_read_projection USING gist (location_geom) WHERE (status = 'ACTIVE'::onmaru.catalog_place_status)`
- Index `map_place_read_projection_list_keyset_idx`: `CREATE INDEX map_place_read_projection_list_keyset_idx ON onmaru.map_place_read_projection USING btree (revision_id, sort_key, place_id)`
- Index `map_place_read_projection_location_gix`: `CREATE INDEX map_place_read_projection_location_gix ON onmaru.map_place_read_projection USING gist (location_geom)`
- Index `map_place_read_projection_pkey`: `CREATE UNIQUE INDEX map_place_read_projection_pkey ON onmaru.map_place_read_projection USING btree (revision_id, place_id)`
- Index `map_place_read_projection_public_id_uq`: `CREATE UNIQUE INDEX map_place_read_projection_public_id_uq ON onmaru.map_place_read_projection USING btree (revision_id, public_id)`
- Index `map_place_read_projection_region_keyset_idx`: `CREATE INDEX map_place_read_projection_region_keyset_idx ON onmaru.map_place_read_projection USING btree (revision_id, sigungu_code, sort_key, place_id)`
- Index `map_place_read_projection_status_category_idx`: `CREATE INDEX map_place_read_projection_status_category_idx ON onmaru.map_place_read_projection USING btree (revision_id, status, display_category, sort_key, place_id)`

## onmaru.map_projection_publications

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| projection_name | character varying (varchar) | NO |  |
| mapping_version | character varying (varchar) | NO |  |
| row_count | integer (int4) | NO |  |
| checksum | character varying (varchar) | NO |  |
| published_at | timestamp with time zone (timestamptz) | NO |  |
| status | USER-DEFINED (catalog_dataset_status) | NO |  |

- `map_projection_publications_checksum_ck` (c): `CHECK (checksum::text ~ '^[0-9a-f]{64}$'::text)`
- `map_projection_publications_count_ck` (c): `CHECK (row_count >= 0)`
- `map_projection_publications_mapping_ck` (c): `CHECK (btrim(mapping_version::text) <> ''::text)`
- `map_projection_publications_name_ck` (c): `CHECK (btrim(projection_name::text) <> ''::text)`
- `map_projection_publications_pkey` (p): `PRIMARY KEY (revision_id, projection_name)`
- `map_projection_publications_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id) ON DELETE CASCADE`
- Index `map_projection_publications_pkey`: `CREATE UNIQUE INDEX map_projection_publications_pkey ON onmaru.map_projection_publications USING btree (revision_id, projection_name)`

## onmaru.map_region_display_names

| Column | Type | Nullable | Default |
|---|---|---|---|
| provider_code | character varying (varchar) | NO |  |
| name | character varying (varchar) | NO |  |
| level | USER-DEFINED (catalog_region_level) | NO |  |

- `map_region_display_names_pkey` (p): `PRIMARY KEY (provider_code)`
- Index `map_region_display_names_pkey`: `CREATE UNIQUE INDEX map_region_display_names_pkey ON onmaru.map_region_display_names USING btree (provider_code)`

## onmaru.map_room_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| room_id | uuid (uuid) | NO |  |
| seq | bigint (int8) | NO |  |
| event_type | USER-DEFINED (map_room_event_type) | NO |  |
| actor_member_id | uuid (uuid) | YES |  |
| session_id | uuid (uuid) | YES |  |
| client_op_id | uuid (uuid) | YES |  |
| pin_id | uuid (uuid) | YES |  |
| payload | jsonb (jsonb) | NO | '{}'::jsonb |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `map_room_events_actor_member_id_fkey` (f): `FOREIGN KEY (actor_member_id) REFERENCES onmaru.identity_members(id)`
- `map_room_events_payload_object_ck` (c): `CHECK (jsonb_typeof(payload) = 'object'::text)`
- `map_room_events_pkey` (p): `PRIMARY KEY (room_id, seq)`
- `map_room_events_room_id_fkey` (f): `FOREIGN KEY (room_id) REFERENCES onmaru.map_rooms(id) ON DELETE CASCADE`
- `map_room_events_seq_check` (c): `CHECK (seq > 0)`
- `map_room_events_session_id_fkey` (f): `FOREIGN KEY (session_id) REFERENCES onmaru.map_room_sessions(id) ON DELETE SET NULL`
- Index `map_room_events_actor_idx`: `CREATE INDEX map_room_events_actor_idx ON onmaru.map_room_events USING btree (actor_member_id, created_at) WHERE (actor_member_id IS NOT NULL)`
- Index `map_room_events_client_op_id_uq`: `CREATE UNIQUE INDEX map_room_events_client_op_id_uq ON onmaru.map_room_events USING btree (room_id, client_op_id) WHERE (client_op_id IS NOT NULL)`
- Index `map_room_events_pkey`: `CREATE UNIQUE INDEX map_room_events_pkey ON onmaru.map_room_events USING btree (room_id, seq)`

## onmaru.map_room_invites

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| room_id | uuid (uuid) | NO |  |
| token_hash | character varying (varchar) | NO |  |
| created_by | uuid (uuid) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| revoked_at | timestamp with time zone (timestamptz) | YES |  |

- `map_room_invites_created_by_fkey` (f): `FOREIGN KEY (created_by) REFERENCES onmaru.identity_members(id)`
- `map_room_invites_expiry_ck` (c): `CHECK (expires_at > created_at)`
- `map_room_invites_pkey` (p): `PRIMARY KEY (id)`
- `map_room_invites_room_id_fkey` (f): `FOREIGN KEY (room_id) REFERENCES onmaru.map_rooms(id) ON DELETE CASCADE`
- `map_room_invites_token_hash_format_ck` (c): `CHECK (token_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `map_room_invites_token_hash_uq` (u): `UNIQUE (token_hash)`
- Index `map_room_invites_expires_at_idx`: `CREATE INDEX map_room_invites_expires_at_idx ON onmaru.map_room_invites USING btree (expires_at) WHERE (revoked_at IS NULL)`
- Index `map_room_invites_pkey`: `CREATE UNIQUE INDEX map_room_invites_pkey ON onmaru.map_room_invites USING btree (id)`
- Index `map_room_invites_room_id_idx`: `CREATE INDEX map_room_invites_room_id_idx ON onmaru.map_room_invites USING btree (room_id)`
- Index `map_room_invites_token_hash_uq`: `CREATE UNIQUE INDEX map_room_invites_token_hash_uq ON onmaru.map_room_invites USING btree (token_hash)`

## onmaru.map_room_members

| Column | Type | Nullable | Default |
|---|---|---|---|
| room_id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| role | USER-DEFINED (map_room_role) | NO |  |
| joined_at | timestamp with time zone (timestamptz) | NO |  |

- `map_room_members_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `map_room_members_pkey` (p): `PRIMARY KEY (room_id, member_id)`
- `map_room_members_room_id_fkey` (f): `FOREIGN KEY (room_id) REFERENCES onmaru.map_rooms(id) ON DELETE CASCADE`
- Index `map_room_members_member_joined_at_idx`: `CREATE INDEX map_room_members_member_joined_at_idx ON onmaru.map_room_members USING btree (member_id, joined_at DESC)`
- Index `map_room_members_pkey`: `CREATE UNIQUE INDEX map_room_members_pkey ON onmaru.map_room_members USING btree (room_id, member_id)`

## onmaru.map_room_pins

| Column | Type | Nullable | Default |
|---|---|---|---|
| room_id | uuid (uuid) | NO |  |
| pin_id | uuid (uuid) | NO |  |
| place_public_id | character varying (varchar) | NO |  |
| place_name | character varying (varchar) | NO |  |
| lat | numeric (numeric) | NO |  |
| lng | numeric (numeric) | NO |  |
| added_by | uuid (uuid) | NO |  |
| added_at | timestamp with time zone (timestamptz) | NO |  |
| added_seq | bigint (int8) | NO |  |
| removed_by | uuid (uuid) | YES |  |
| removed_at | timestamp with time zone (timestamptz) | YES |  |
| removed_seq | bigint (int8) | YES |  |

- `map_room_pins_added_by_fkey` (f): `FOREIGN KEY (added_by) REFERENCES onmaru.identity_members(id)`
- `map_room_pins_added_seq_check` (c): `CHECK (added_seq > 0)`
- `map_room_pins_added_seq_uq` (u): `UNIQUE (room_id, added_seq)`
- `map_room_pins_check` (c): `CHECK (removed_seq IS NULL OR removed_seq > added_seq)`
- `map_room_pins_lat_ck` (c): `CHECK (lat >= '-90'::integer::numeric AND lat <= 90::numeric)`
- `map_room_pins_lng_ck` (c): `CHECK (lng >= '-180'::integer::numeric AND lng <= 180::numeric)`
- `map_room_pins_name_ck` (c): `CHECK (char_length(place_name::text) >= 1 AND char_length(place_name::text) <= 80)`
- `map_room_pins_pkey` (p): `PRIMARY KEY (room_id, pin_id)`
- `map_room_pins_place_public_id_fkey` (f): `FOREIGN KEY (place_public_id) REFERENCES onmaru.catalog_place_public_ids(public_id)`
- `map_room_pins_removed_by_fkey` (f): `FOREIGN KEY (removed_by) REFERENCES onmaru.identity_members(id)`
- `map_room_pins_removed_ck` (c): `CHECK ((removed_at IS NULL) = (removed_by IS NULL) AND (removed_at IS NULL) = (removed_seq IS NULL))`
- `map_room_pins_room_id_fkey` (f): `FOREIGN KEY (room_id) REFERENCES onmaru.map_rooms(id) ON DELETE CASCADE`
- Index `map_room_pins_active_order_idx`: `CREATE INDEX map_room_pins_active_order_idx ON onmaru.map_room_pins USING btree (room_id, added_seq) WHERE (removed_at IS NULL)`
- Index `map_room_pins_active_place_uq`: `CREATE UNIQUE INDEX map_room_pins_active_place_uq ON onmaru.map_room_pins USING btree (room_id, place_public_id) WHERE (removed_at IS NULL)`
- Index `map_room_pins_added_by_idx`: `CREATE INDEX map_room_pins_added_by_idx ON onmaru.map_room_pins USING btree (added_by)`
- Index `map_room_pins_added_seq_uq`: `CREATE UNIQUE INDEX map_room_pins_added_seq_uq ON onmaru.map_room_pins USING btree (room_id, added_seq)`
- Index `map_room_pins_pkey`: `CREATE UNIQUE INDEX map_room_pins_pkey ON onmaru.map_room_pins USING btree (room_id, pin_id)`

## onmaru.map_room_sessions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| room_id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| instance_id | character varying (varchar) | NO |  |
| connected_at | timestamp with time zone (timestamptz) | NO |  |
| disconnected_at | timestamp with time zone (timestamptz) | YES |  |
| end_reason | character varying (varchar) | YES |  |

- `map_room_sessions_end_ck` (c): `CHECK ((disconnected_at IS NULL) = (end_reason IS NULL))`
- `map_room_sessions_end_reason_ck` (c): `CHECK (end_reason IS NULL OR (end_reason::text = ANY (ARRAY['CLIENT_CLOSED'::character varying, 'HEARTBEAT_TIMEOUT'::character varying, 'SLOW_CONSUMER'::character varying, 'ROOM_CLOSED'::character varying, 'SERVER_SHUTDOWN'::character varying, 'AUTH_EXPIRED'::character varying, 'SUPERSEDED'::character varying]::text[])))`
- `map_room_sessions_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id)`
- `map_room_sessions_pkey` (p): `PRIMARY KEY (id)`
- `map_room_sessions_room_id_fkey` (f): `FOREIGN KEY (room_id) REFERENCES onmaru.map_rooms(id) ON DELETE CASCADE`
- Index `map_room_sessions_member_connected_at_idx`: `CREATE INDEX map_room_sessions_member_connected_at_idx ON onmaru.map_room_sessions USING btree (member_id, connected_at DESC)`
- Index `map_room_sessions_pkey`: `CREATE UNIQUE INDEX map_room_sessions_pkey ON onmaru.map_room_sessions USING btree (id)`
- Index `map_room_sessions_room_connected_at_idx`: `CREATE INDEX map_room_sessions_room_connected_at_idx ON onmaru.map_room_sessions USING btree (room_id, connected_at)`

## onmaru.map_rooms

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| created_by | uuid (uuid) | NO |  |
| status | USER-DEFINED (map_room_status) | NO | 'ACTIVE'::onmaru.map_room_status |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | YES |  |
| closed_at | timestamp with time zone (timestamptz) | YES |  |
| closed_by | uuid (uuid) | YES |  |
| last_event_seq | bigint (int8) | NO | 0 |
| room_kind | text (text) | NO | 'MAP'::text |

- `map_room_kind_uk` (u): `UNIQUE (id, room_kind)`
- `map_room_lifetime_ck` (c): `CHECK (room_kind = 'MAP'::text AND expires_at IS NOT NULL OR room_kind = 'PLANNER'::text AND expires_at IS NULL)`
- `map_rooms_closed_by_fkey` (f): `FOREIGN KEY (closed_by) REFERENCES onmaru.identity_members(id)`
- `map_rooms_closed_ck` (c): `CHECK ((status = 'CLOSED'::onmaru.map_room_status) = (closed_at IS NOT NULL))`
- `map_rooms_created_by_fkey` (f): `FOREIGN KEY (created_by) REFERENCES onmaru.identity_members(id)`
- `map_rooms_expiry_ck` (c): `CHECK (expires_at > created_at)`
- `map_rooms_last_event_seq_check` (c): `CHECK (last_event_seq >= 0)`
- `map_rooms_pkey` (p): `PRIMARY KEY (id)`
- Index `map_room_kind_uk`: `CREATE UNIQUE INDEX map_room_kind_uk ON onmaru.map_rooms USING btree (id, room_kind)`
- Index `map_rooms_active_expires_at_idx`: `CREATE INDEX map_rooms_active_expires_at_idx ON onmaru.map_rooms USING btree (expires_at) WHERE (status = 'ACTIVE'::onmaru.map_room_status)`
- Index `map_rooms_created_by_idx`: `CREATE INDEX map_rooms_created_by_idx ON onmaru.map_rooms USING btree (created_by)`
- Index `map_rooms_pkey`: `CREATE UNIQUE INDEX map_rooms_pkey ON onmaru.map_rooms USING btree (id)`

## onmaru.map_scope_count_projection

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| scope_type | character varying (varchar) | NO |  |
| region_code | character varying (varchar) | NO |  |
| canonical_category | character varying (varchar) | NO |  |
| place_count | integer (int4) | NO |  |

- `map_scope_count_projection_category_ck` (c): `CHECK (btrim(canonical_category::text) <> ''::text)`
- `map_scope_count_projection_count_ck` (c): `CHECK (place_count >= 0)`
- `map_scope_count_projection_pkey` (p): `PRIMARY KEY (revision_id, scope_type, region_code, canonical_category)`
- `map_scope_count_projection_region_ck` (c): `CHECK (btrim(region_code::text) <> ''::text)`
- `map_scope_count_projection_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id) ON DELETE CASCADE`
- `map_scope_count_projection_scope_ck` (c): `CHECK (scope_type::text = ANY (ARRAY['DISTRICT'::character varying, 'REGION'::character varying]::text[]))`
- Index `map_scope_count_projection_lookup_idx`: `CREATE INDEX map_scope_count_projection_lookup_idx ON onmaru.map_scope_count_projection USING btree (revision_id, scope_type, region_code, canonical_category)`
- Index `map_scope_count_projection_pkey`: `CREATE UNIQUE INDEX map_scope_count_projection_pkey ON onmaru.map_scope_count_projection USING btree (revision_id, scope_type, region_code, canonical_category)`

## onmaru.operations_admission

| Column | Type | Nullable | Default |
|---|---|---|---|
| scope_key | character varying (varchar) | NO |  |
| window_start | timestamp with time zone (timestamptz) | NO |  |
| consumed | integer (int4) | NO |  |
| active_count | integer (int4) | NO |  |

- `operations_admission_active_count_ck` (c): `CHECK (active_count >= 0)`
- `operations_admission_consumed_ck` (c): `CHECK (consumed >= 0)`
- `operations_admission_pkey` (p): `PRIMARY KEY (scope_key)`
- Index `operations_admission_pkey`: `CREATE UNIQUE INDEX operations_admission_pkey ON onmaru.operations_admission USING btree (scope_key)`

## onmaru.operations_admission_audit

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO | gen_random_uuid() |
| scope_key | character varying (varchar) | NO |  |
| operation | character varying (varchar) | NO |  |
| subject_type | character varying (varchar) | NO |  |
| window_start | timestamp with time zone (timestamptz) | NO |  |
| decision | character varying (varchar) | NO |  |
| reason | character varying (varchar) | YES |  |
| limit_value | integer (int4) | NO |  |
| consumed_after | integer (int4) | NO |  |
| active_after | integer (int4) | NO |  |
| retry_after_ms | bigint (int8) | NO |  |
| occurred_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `operations_admission_audit_active_after_ck` (c): `CHECK (active_after >= 0)`
- `operations_admission_audit_consumed_after_ck` (c): `CHECK (consumed_after >= 0)`
- `operations_admission_audit_decision_ck` (c): `CHECK (decision::text = ANY (ARRAY['ALLOWED'::character varying, 'REJECTED'::character varying]::text[]))`
- `operations_admission_audit_limit_value_ck` (c): `CHECK (limit_value > 0)`
- `operations_admission_audit_operation_ck` (c): `CHECK (btrim(operation::text) <> ''::text)`
- `operations_admission_audit_pkey` (p): `PRIMARY KEY (id)`
- `operations_admission_audit_reason_ck` (c): `CHECK (reason IS NULL OR (reason::text = ANY (ARRAY['ACTIVE_LIMIT'::character varying, 'QUOTA_EXCEEDED'::character varying]::text[])))`
- `operations_admission_audit_retry_after_ms_ck` (c): `CHECK (retry_after_ms >= 0)`
- `operations_admission_audit_subject_type_ck` (c): `CHECK (subject_type::text = ANY (ARRAY['GUEST'::character varying, 'IP'::character varying, 'MEMBER'::character varying]::text[]))`
- Index `operations_admission_audit_operation_decision_occurred_idx`: `CREATE INDEX operations_admission_audit_operation_decision_occurred_idx ON onmaru.operations_admission_audit USING btree (operation, decision, occurred_at DESC)`
- Index `operations_admission_audit_pkey`: `CREATE UNIQUE INDEX operations_admission_audit_pkey ON onmaru.operations_admission_audit USING btree (id)`
- Index `operations_admission_audit_scope_occurred_idx`: `CREATE INDEX operations_admission_audit_scope_occurred_idx ON onmaru.operations_admission_audit USING btree (scope_key, occurred_at DESC)`

## onmaru.operations_admission_reservations

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| scope_key | character varying (varchar) | NO |  |
| window_start | timestamp with time zone (timestamptz) | NO |  |
| active_slot | boolean (bool) | NO |  |
| run_id | uuid (uuid) | YES |  |
| settled_at | timestamp with time zone (timestamptz) | YES |  |
| refunded | boolean (bool) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| refund_eligible | boolean (bool) | NO | true |
| expires_at | timestamp with time zone (timestamptz) | NO | (clock_timestamp() + '00:05:00'::interval) |
| monthly_ledger_id | uuid (uuid) | YES |  |
| request_id | character varying (varchar) | YES |  |

- `operations_admission_monthly_ledger_fk` (f): `FOREIGN KEY (monthly_ledger_id) REFERENCES onmaru.journey_ai_credit_ledger(id)`
- `operations_admission_reservations_check` (c): `CHECK ((settled_at IS NULL) = (refunded IS NULL))`
- `operations_admission_reservations_pkey` (p): `PRIMARY KEY (id)`
- `operations_admission_reservations_run_id_key` (u): `UNIQUE (run_id)`
- `operations_admission_reservations_scope_key_fkey` (f): `FOREIGN KEY (scope_key) REFERENCES onmaru.operations_admission(scope_key)`
- Index `operations_admission_monthly_ledger_unique`: `CREATE UNIQUE INDEX operations_admission_monthly_ledger_unique ON onmaru.operations_admission_reservations USING btree (monthly_ledger_id) WHERE (monthly_ledger_id IS NOT NULL)`
- Index `operations_admission_request_id_unique`: `CREATE UNIQUE INDEX operations_admission_request_id_unique ON onmaru.operations_admission_reservations USING btree (scope_key, request_id) WHERE (request_id IS NOT NULL)`
- Index `operations_admission_reservations_pending_idx`: `CREATE INDEX operations_admission_reservations_pending_idx ON onmaru.operations_admission_reservations USING btree (run_id) WHERE (settled_at IS NULL)`
- Index `operations_admission_reservations_pkey`: `CREATE UNIQUE INDEX operations_admission_reservations_pkey ON onmaru.operations_admission_reservations USING btree (id)`
- Index `operations_admission_reservations_run_id_key`: `CREATE UNIQUE INDEX operations_admission_reservations_run_id_key ON onmaru.operations_admission_reservations USING btree (run_id)`

## onmaru.operations_outbox_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| event_id | uuid (uuid) | NO |  |
| document_id | character varying (varchar) | NO |  |
| revision | character varying (varchar) | NO |  |
| event_type | character varying (varchar) | NO |  |
| payload | jsonb (jsonb) | NO |  |
| available_at | timestamp with time zone (timestamptz) | NO |  |
| attempts | integer (int4) | NO | 0 |
| delivered_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | CURRENT_TIMESTAMP |

- `operations_outbox_events_attempts_ck` (c): `CHECK (attempts >= 0)`
- `operations_outbox_events_payload_object_ck` (c): `CHECK (jsonb_typeof(payload) = 'object'::text)`
- `operations_outbox_events_pkey` (p): `PRIMARY KEY (event_id)`
- Index `operations_outbox_events_pkey`: `CREATE UNIQUE INDEX operations_outbox_events_pkey ON onmaru.operations_outbox_events USING btree (event_id)`
- Index `operations_outbox_events_undelivered_idx`: `CREATE INDEX operations_outbox_events_undelivered_idx ON onmaru.operations_outbox_events USING btree (available_at, event_id) WHERE (delivered_at IS NULL)`

## onmaru.operations_retention_deletion_ledger

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| resource_type | character varying (varchar) | NO |  |
| resource_id | character varying (varchar) | NO |  |
| reason | character varying (varchar) | NO |  |
| deleted_at | timestamp with time zone (timestamptz) | NO |  |
| details | jsonb (jsonb) | NO | '{}'::jsonb |

- `operations_retention_deletion_ledger_details_object_ck` (c): `CHECK (jsonb_typeof(details) = 'object'::text)`
- `operations_retention_deletion_ledger_pkey` (p): `PRIMARY KEY (id)`
- `operations_retention_deletion_ledger_reason_ck` (c): `CHECK (btrim(reason::text) <> ''::text)`
- `operations_retention_deletion_ledger_resource_id_ck` (c): `CHECK (btrim(resource_id::text) <> ''::text)`
- `operations_retention_deletion_ledger_resource_type_ck` (c): `CHECK (btrim(resource_type::text) <> ''::text)`
- Index `operations_retention_deletion_ledger_deleted_at_idx`: `CREATE INDEX operations_retention_deletion_ledger_deleted_at_idx ON onmaru.operations_retention_deletion_ledger USING btree (deleted_at)`
- Index `operations_retention_deletion_ledger_pkey`: `CREATE UNIQUE INDEX operations_retention_deletion_ledger_pkey ON onmaru.operations_retention_deletion_ledger USING btree (id)`
- Index `operations_retention_deletion_ledger_resource_uq`: `CREATE UNIQUE INDEX operations_retention_deletion_ledger_resource_uq ON onmaru.operations_retention_deletion_ledger USING btree (resource_type, resource_id, reason)`

## onmaru.operations_sync_checkpoints

| Column | Type | Nullable | Default |
|---|---|---|---|
| run_id | uuid (uuid) | NO |  |
| partition_key | character varying (varchar) | NO |  |
| next_page | integer (int4) | YES |  |
| source_cursor | character varying (varchar) | YES |  |
| expected_total | integer (int4) | YES |  |
| seen_count | integer (int4) | NO |  |
| last_source_modified | character varying (varchar) | YES |  |
| last_external_id | character varying (varchar) | YES |  |

- `operations_sync_checkpoints_expected_total_ck` (c): `CHECK (expected_total IS NULL OR expected_total >= 0)`
- `operations_sync_checkpoints_next_page_ck` (c): `CHECK (next_page IS NULL OR next_page > 0)`
- `operations_sync_checkpoints_pkey` (p): `PRIMARY KEY (run_id, partition_key)`
- `operations_sync_checkpoints_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.operations_sync_runs(id)`
- `operations_sync_checkpoints_seen_count_ck` (c): `CHECK (seen_count >= 0)`
- Index `operations_sync_checkpoints_pkey`: `CREATE UNIQUE INDEX operations_sync_checkpoints_pkey ON onmaru.operations_sync_checkpoints USING btree (run_id, partition_key)`

## onmaru.operations_sync_failures

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| run_id | uuid (uuid) | NO |  |
| occurred_at | timestamp with time zone (timestamptz) | NO |  |
| endpoint | character varying (varchar) | YES |  |
| content_id | character varying (varchar) | YES |  |
| error_code | character varying (varchar) | NO |  |
| message | character varying (varchar) | NO |  |
| retryable | boolean (bool) | NO |  |

- `operations_sync_failures_error_code_ck` (c): `CHECK (error_code::text ~ '^[A-Z][A-Z0-9_]{0,63}$'::text)`
- `operations_sync_failures_pkey` (p): `PRIMARY KEY (id)`
- `operations_sync_failures_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.operations_sync_runs(id) ON DELETE CASCADE`
- Index `operations_sync_failures_pkey`: `CREATE UNIQUE INDEX operations_sync_failures_pkey ON onmaru.operations_sync_failures USING btree (id)`
- Index `operations_sync_failures_run_page_idx`: `CREATE INDEX operations_sync_failures_run_page_idx ON onmaru.operations_sync_failures USING btree (run_id, occurred_at DESC, id DESC)`

## onmaru.operations_sync_leases

| Column | Type | Nullable | Default |
|---|---|---|---|
| dataset | character varying (varchar) | NO |  |
| owner_token | character varying (varchar) | NO |  |
| generation | integer (int4) | NO |  |
| lease_until | timestamp with time zone (timestamptz) | NO |  |

- `operations_sync_leases_generation_ck` (c): `CHECK (generation > 0)`
- `operations_sync_leases_pkey` (p): `PRIMARY KEY (dataset)`
- Index `operations_sync_leases_lease_until_idx`: `CREATE INDEX operations_sync_leases_lease_until_idx ON onmaru.operations_sync_leases USING btree (lease_until)`
- Index `operations_sync_leases_pkey`: `CREATE UNIQUE INDEX operations_sync_leases_pkey ON onmaru.operations_sync_leases USING btree (dataset)`

## onmaru.operations_sync_quarantine

| Column | Type | Nullable | Default |
|---|---|---|---|
| run_id | uuid (uuid) | NO |  |
| record_key | character varying (varchar) | NO |  |
| error_code | character varying (varchar) | NO |  |
| payload_hash | character varying (varchar) | NO |  |
| redacted_payload | jsonb (jsonb) | YES |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |

- `operations_sync_quarantine_payload_hash_ck` (c): `CHECK (payload_hash::text ~ '^[0-9a-f]{64}$'::text)`
- `operations_sync_quarantine_pkey` (p): `PRIMARY KEY (run_id, record_key)`
- `operations_sync_quarantine_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.operations_sync_runs(id)`
- Index `operations_sync_quarantine_expires_at_idx`: `CREATE INDEX operations_sync_quarantine_expires_at_idx ON onmaru.operations_sync_quarantine USING btree (expires_at)`
- Index `operations_sync_quarantine_pkey`: `CREATE UNIQUE INDEX operations_sync_quarantine_pkey ON onmaru.operations_sync_quarantine USING btree (run_id, record_key)`

## onmaru.operations_sync_runs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| dataset | character varying (varchar) | NO |  |
| scheduled_for | timestamp with time zone (timestamptz) | NO |  |
| attempt | integer (int4) | NO |  |
| status | USER-DEFINED (operations_sync_run_status) | NO |  |
| revision_id | uuid (uuid) | YES |  |
| started_at | timestamp with time zone (timestamptz) | YES |  |
| finished_at | timestamp with time zone (timestamptz) | YES |  |
| next_attempt_at | timestamp with time zone (timestamptz) | YES |  |
| error_code | character varying (varchar) | YES |  |
| counts | jsonb (jsonb) | NO | '{}'::jsonb |
| trigger_source | character varying (varchar) | YES |  |
| lifecycle_status | character varying (varchar) | YES |  |
| failure_phase | character varying (varchar) | YES |  |
| lease_generation | integer (int4) | YES |  |
| scope | character varying (varchar) | NO | 'ALL'::character varying |
| requested_at | timestamp with time zone (timestamptz) | YES |  |
| current_stage | character varying (varchar) | YES |  |
| progress_completed | bigint (int8) | YES |  |
| progress_total | bigint (int8) | YES |  |

- `operations_sync_runs_attempt_ck` (c): `CHECK (attempt > 0)`
- `operations_sync_runs_counts_object_ck` (c): `CHECK (jsonb_typeof(counts) = 'object'::text)`
- `operations_sync_runs_dataset_scheduled_for_attempt_uq` (u): `UNIQUE (dataset, scheduled_for, attempt)`
- `operations_sync_runs_lease_generation_ck` (c): `CHECK (lease_generation IS NULL OR lease_generation > 0)`
- `operations_sync_runs_pkey` (p): `PRIMARY KEY (id)`
- `operations_sync_runs_progress_ck` (c): `CHECK ((progress_completed IS NULL OR progress_completed >= 0) AND (progress_total IS NULL OR progress_total >= 0) AND (progress_completed IS NULL OR progress_total IS NULL OR progress_completed <= progress_total))`
- `operations_sync_runs_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- `operations_sync_runs_scheduler_code_ck` (c): `CHECK (lifecycle_status IS NULL OR error_code IS NULL OR error_code::text ~ '^[A-Z][A-Z0-9_]{0,63}$'::text)`
- `operations_sync_runs_scheduler_lifecycle_ck` (c): `CHECK (lifecycle_status IS NULL OR trigger_source IS NOT NULL AND (trigger_source::text = ANY (ARRAY['application-ready'::character varying, 'scheduled-cron'::character varying, 'manual'::character varying]::text[])) AND started_at IS NOT NULL AND
CASE lifecycle_status
    WHEN 'STARTED'::text THEN status = 'RUNNING'::onmaru.operations_sync_run_status AND finished_at IS NULL AND failure_phase IS NULL AND error_code IS NULL
    WHEN 'COMPLETED'::text THEN status = 'SUCCEEDED'::onmaru.operations_sync_run_status AND finished_at IS NOT NULL AND failure_phase IS NULL AND error_code IS NULL
    WHEN 'FAILED'::text THEN status = 'FAILED'::onmaru.operations_sync_run_status AND finished_at IS NOT NULL AND failure_phase IS NOT NULL AND error_code IS NOT NULL
    WHEN 'SKIPPED'::text THEN status = 'ABANDONED'::onmaru.operations_sync_run_status AND finished_at IS NOT NULL AND failure_phase IS NOT NULL AND error_code IS NOT NULL
    ELSE false
END)`
- `operations_sync_runs_scheduler_phase_ck` (c): `CHECK (lifecycle_status IS NULL OR failure_phase IS NULL OR (failure_phase::text = ANY (ARRAY['DEPENDENCY_CHECK'::character varying, 'INITIALIZE'::character varying, 'LEASE'::character varying, 'SYNC'::character varying, 'FETCH'::character varying, 'MAP'::character varying, 'STAGE'::character varying, 'PUBLISH'::character varying]::text[])))`
- `operations_sync_runs_scope_ck` (c): `CHECK (scope::text = ANY (ARRAY['ALL'::character varying, 'VILLAGES'::character varying, 'STAYS'::character varying, 'ROUTES'::character varying]::text[]))`
- `operations_sync_runs_terminal_finished_at_ck` (c): `CHECK ((status <> ALL (ARRAY['SUCCEEDED'::onmaru.operations_sync_run_status, 'FAILED'::onmaru.operations_sync_run_status, 'ABANDONED'::onmaru.operations_sync_run_status])) OR finished_at IS NOT NULL)`
- Index `operations_sync_runs_dataset_latest_idx`: `CREATE INDEX operations_sync_runs_dataset_latest_idx ON onmaru.operations_sync_runs USING btree (dataset, COALESCE(started_at, scheduled_for) DESC, id DESC)`
- Index `operations_sync_runs_dataset_scheduled_for_attempt_uq`: `CREATE UNIQUE INDEX operations_sync_runs_dataset_scheduled_for_attempt_uq ON onmaru.operations_sync_runs USING btree (dataset, scheduled_for, attempt)`
- Index `operations_sync_runs_dataset_status_idx`: `CREATE INDEX operations_sync_runs_dataset_status_idx ON onmaru.operations_sync_runs USING btree (dataset, status)`
- Index `operations_sync_runs_pkey`: `CREATE UNIQUE INDEX operations_sync_runs_pkey ON onmaru.operations_sync_runs USING btree (id)`
- Index `operations_sync_runs_revision_id_idx`: `CREATE INDEX operations_sync_runs_revision_id_idx ON onmaru.operations_sync_runs USING btree (revision_id)`

## onmaru.operations_sync_schedules

| Column | Type | Nullable | Default |
|---|---|---|---|
| dataset | character varying (varchar) | NO |  |
| timezone | character varying (varchar) | NO |  |
| local_time | character varying (varchar) | NO |  |
| enabled | boolean (bool) | NO |  |
| next_due_at | timestamp with time zone (timestamptz) | NO |  |

- `operations_sync_schedules_local_time_ck` (c): `CHECK (local_time::text ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'::text)`
- `operations_sync_schedules_pkey` (p): `PRIMARY KEY (dataset)`
- Index `operations_sync_schedules_next_due_at_idx`: `CREATE INDEX operations_sync_schedules_next_due_at_idx ON onmaru.operations_sync_schedules USING btree (next_due_at) WHERE enabled`
- Index `operations_sync_schedules_pkey`: `CREATE UNIQUE INDEX operations_sync_schedules_pkey ON onmaru.operations_sync_schedules USING btree (dataset)`

## onmaru.operations_sync_watermarks

| Column | Type | Nullable | Default |
|---|---|---|---|
| dataset | character varying (varchar) | NO |  |
| source_modified_at | character varying (varchar) | YES |  |
| external_id | character varying (varchar) | YES |  |
| last_full_success_at | timestamp with time zone (timestamptz) | YES |  |
| last_success_at | timestamp with time zone (timestamptz) | YES |  |
| revision_id | uuid (uuid) | NO |  |

- `operations_sync_watermarks_pkey` (p): `PRIMARY KEY (dataset)`
- `operations_sync_watermarks_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- Index `operations_sync_watermarks_pkey`: `CREATE UNIQUE INDEX operations_sync_watermarks_pkey ON onmaru.operations_sync_watermarks USING btree (dataset)`

## onmaru.planner_catalog

| Column | Type | Nullable | Default |
|---|---|---|---|
| public_id | character varying (varchar) | NO |  |
| revision_id | uuid (uuid) | NO |  |
| provider | text (text) | NO |  |
| category | text (text) | NO |  |
| data_as_of | date (date) | NO |  |
| name | text (text) | NO |  |
| address | text (text) | NO |  |
| region_code | text (text) | NO |  |
| lat | double precision (float8) | NO |  |
| lng | double precision (float8) | NO |  |
| terms | text (text) | NO |  |
| active | boolean (bool) | NO | true |

- `planner_catalog_category_check` (c): `CHECK (category = ANY (ARRAY['HANOK'::text, 'FOOD'::text, 'CAFE'::text, 'STAY'::text]))`
- `planner_catalog_lat_check` (c): `CHECK (lat >= '-90'::integer::double precision AND lat <= 90::double precision)`
- `planner_catalog_lng_check` (c): `CHECK (lng >= '-180'::integer::double precision AND lng <= 180::double precision)`
- `planner_catalog_pkey` (p): `PRIMARY KEY (public_id)`
- `planner_catalog_provider_check` (c): `CHECK (provider = ANY (ARRAY['ONMARU'::text, 'SEMAS'::text]))`
- `planner_catalog_public_id_check` (c): `CHECK (public_id::text ~ '^p-[a-z0-9]+(-[a-z0-9]+)*$'::text AND public_id::text !~~ 'p-ext-%'::text)`
- Index `planner_catalog_bigrams`: `CREATE INDEX planner_catalog_bigrams ON onmaru.planner_catalog USING gin (onmaru.planner_bigrams(terms)) WHERE active`
- Index `planner_catalog_geo`: `CREATE INDEX planner_catalog_geo ON onmaru.planner_catalog USING btree (lat, lng) WHERE active`
- Index `planner_catalog_pkey`: `CREATE UNIQUE INDEX planner_catalog_pkey ON onmaru.planner_catalog USING btree (public_id)`
- Index `planner_catalog_rank_prefix`: `CREATE INDEX planner_catalog_rank_prefix ON onmaru.planner_catalog USING btree ((
CASE
    WHEN (category = 'HANOK'::text) THEN 0
    ELSE 1
END), name, public_id) WHERE active`
- Index `planner_catalog_region`: `CREATE INDEX planner_catalog_region ON onmaru.planner_catalog USING btree (region_code, category, name, public_id) WHERE active`

## onmaru.planner_grid

| Column | Type | Nullable | Default |
|---|---|---|---|
| level | integer (int4) | NO |  |
| category | text (text) | NO |  |
| cell_id | text (text) | NO |  |
| lat | double precision (float8) | NO |  |
| lng | double precision (float8) | NO |  |
| total | integer (int4) | NO |  |

- `planner_grid_level_check` (c): `CHECK (level = ANY (ARRAY[3, 4]))`
- `planner_grid_pkey` (p): `PRIMARY KEY (level, category, cell_id)`
- `planner_grid_total_check` (c): `CHECK (total > 0)`
- Index `planner_grid_pkey`: `CREATE UNIQUE INDEX planner_grid_pkey ON onmaru.planner_grid USING btree (level, category, cell_id)`

## onmaru.planner_place_search

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| region_id | uuid (uuid) | NO |  |
| category | character varying (varchar) | NO |  |
| normalized_name | text (text) | NO |  |
| branch_name | text (text) | YES |  |
| industry_code | character varying (varchar) | YES |  |

- `planner_place_search_normalized_name_check` (c): `CHECK (btrim(normalized_name) <> ''::text)`
- `planner_place_search_pkey` (p): `PRIMARY KEY (revision_id, place_id)`
- `planner_place_search_revision_id_place_id_fkey` (f): `FOREIGN KEY (revision_id, place_id) REFERENCES onmaru.catalog_place_versions(revision_id, place_id)`
- `planner_place_search_revision_id_region_id_category_fkey` (f): `FOREIGN KEY (revision_id, region_id, category) REFERENCES onmaru.planner_region_coverage(revision_id, region_id, category)`
- Index `planner_area_idx`: `CREATE INDEX planner_area_idx ON onmaru.planner_place_search USING btree (revision_id, region_id, category)`
- Index `planner_place_search_pkey`: `CREATE UNIQUE INDEX planner_place_search_pkey ON onmaru.planner_place_search USING btree (revision_id, place_id)`

## onmaru.planner_region_coverage

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| region_id | uuid (uuid) | NO |  |
| category | character varying (varchar) | NO |  |
| data_as_of | date (date) | NO |  |

- `planner_region_coverage_category_check` (c): `CHECK (category::text = ANY (ARRAY['HANOK'::character varying, 'FOOD'::character varying, 'CAFE'::character varying, 'STAY'::character varying]::text[]))`
- `planner_region_coverage_pkey` (p): `PRIMARY KEY (revision_id, region_id, category)`
- `planner_region_coverage_region_id_fkey` (f): `FOREIGN KEY (region_id) REFERENCES onmaru.catalog_regions(id)`
- `planner_region_coverage_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.catalog_dataset_revisions(id)`
- Index `planner_region_coverage_pkey`: `CREATE UNIQUE INDEX planner_region_coverage_pkey ON onmaru.planner_region_coverage USING btree (revision_id, region_id, category)`

## onmaru.planner_turns

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | bigint (int8) | NO |  |
| owner_id | uuid (uuid) | NO |  |
| plan_id | uuid (uuid) | NO |  |
| thread_id | uuid (uuid) | NO |  |
| op_id | uuid (uuid) | NO |  |
| day_id | uuid (uuid) | NO |  |
| fingerprint | bytea (bytea) | NO |  |
| question | character varying (varchar) | NO |  |
| state | text (text) | NO |  |
| response | jsonb (jsonb) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `planner_turns_check` (c): `CHECK ((state = 'DONE'::text) = (response IS NOT NULL))`
- `planner_turns_owner_id_fkey` (f): `FOREIGN KEY (owner_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `planner_turns_owner_id_plan_id_op_id_key` (u): `UNIQUE (owner_id, plan_id, op_id)`
- `planner_turns_pkey` (p): `PRIMARY KEY (id)`
- `planner_turns_plan_id_fkey` (f): `FOREIGN KEY (plan_id) REFERENCES onmaru.trip_plans(id) ON DELETE CASCADE`
- `planner_turns_question_check` (c): `CHECK (btrim(question::text) <> ''::text)`
- `planner_turns_state_check` (c): `CHECK (state = ANY (ARRAY['RUNNING'::text, 'DONE'::text, 'FAILED'::text]))`
- Index `planner_history`: `CREATE INDEX planner_history ON onmaru.planner_turns USING btree (owner_id, plan_id, thread_id, id DESC)`
- Index `planner_turn_active`: `CREATE UNIQUE INDEX planner_turn_active ON onmaru.planner_turns USING btree (owner_id, plan_id, thread_id) WHERE (state = 'RUNNING'::text)`
- Index `planner_turn_budget`: `CREATE INDEX planner_turn_budget ON onmaru.planner_turns USING btree (owner_id, created_at DESC)`
- Index `planner_turns_owner_id_plan_id_op_id_key`: `CREATE UNIQUE INDEX planner_turns_owner_id_plan_id_op_id_key ON onmaru.planner_turns USING btree (owner_id, plan_id, op_id)`
- Index `planner_turns_pkey`: `CREATE UNIQUE INDEX planner_turns_pkey ON onmaru.planner_turns USING btree (id)`

## onmaru.public_content_translations

| Column | Type | Nullable | Default |
|---|---|---|---|
| source_hash | character (bpchar) | NO |  |
| locale | character varying (varchar) | NO |  |
| translated_text | text (text) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `public_content_translations_locale_check` (c): `CHECK (locale::text = ANY (ARRAY['en'::character varying, 'ja'::character varying, 'zh'::character varying]::text[]))`
- `public_content_translations_pkey` (p): `PRIMARY KEY (source_hash, locale)`
- `public_content_translations_translated_text_check` (c): `CHECK (length(translated_text) >= 1 AND length(translated_text) <= 6000)`
- Index `public_content_translations_pkey`: `CREATE UNIQUE INDEX public_content_translations_pkey ON onmaru.public_content_translations USING btree (source_hash, locale)`

## onmaru.push_devices

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO | gen_random_uuid() |
| member_id | uuid (uuid) | NO |  |
| endpoint | character varying (varchar) | NO |  |
| p256dh | character varying (varchar) | NO |  |
| auth_secret | character varying (varchar) | NO |  |
| subscribed_at | timestamp with time zone (timestamptz) | NO | now() |

- `push_devices_endpoint_key` (u): `UNIQUE (endpoint)`
- `push_devices_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `push_devices_pkey` (p): `PRIMARY KEY (id)`
- Index `push_devices_endpoint_key`: `CREATE UNIQUE INDEX push_devices_endpoint_key ON onmaru.push_devices USING btree (endpoint)`
- Index `push_devices_member`: `CREATE INDEX push_devices_member ON onmaru.push_devices USING btree (member_id)`
- Index `push_devices_pkey`: `CREATE UNIQUE INDEX push_devices_pkey ON onmaru.push_devices USING btree (id)`

## onmaru.push_outbox

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO | gen_random_uuid() |
| device_id | uuid (uuid) | NO |  |
| topic | text (text) | NO |  |
| event_key | text (text) | NO |  |
| available_at | timestamp with time zone (timestamptz) | NO | now() |
| expires_at | timestamp with time zone (timestamptz) | NO |  |
| attempts | integer (int4) | NO | 0 |
| result | text (text) | YES |  |

- `push_outbox_device_id_fkey` (f): `FOREIGN KEY (device_id) REFERENCES onmaru.push_devices(id) ON DELETE CASCADE`
- `push_outbox_device_id_topic_event_key_key` (u): `UNIQUE (device_id, topic, event_key)`
- `push_outbox_pkey` (p): `PRIMARY KEY (id)`
- `push_outbox_result_check` (c): `CHECK (result = ANY (ARRAY['sent'::text, 'failed'::text]))`
- `push_outbox_topic_check` (c): `CHECK (topic = ANY (ARRAY['weekly'::text, 'festival'::text, 'review'::text, 'departure'::text, 'edit'::text]))`
- Index `push_cleanup`: `CREATE INDEX push_cleanup ON onmaru.push_outbox USING btree (expires_at)`
- Index `push_due`: `CREATE INDEX push_due ON onmaru.push_outbox USING btree (available_at) WHERE (result IS NULL)`
- Index `push_outbox_device_id_topic_event_key_key`: `CREATE UNIQUE INDEX push_outbox_device_id_topic_event_key_key ON onmaru.push_outbox USING btree (device_id, topic, event_key)`
- Index `push_outbox_pkey`: `CREATE UNIQUE INDEX push_outbox_pkey ON onmaru.push_outbox USING btree (id)`

## onmaru.selected_discovery_active

| Column | Type | Nullable | Default |
|---|---|---|---|
| singleton | boolean (bool) | NO | true |
| revision_id | uuid (uuid) | NO |  |
| activated_at | timestamp with time zone (timestamptz) | NO |  |

- `selected_discovery_active_pkey` (p): `PRIMARY KEY (singleton)`
- `selected_discovery_active_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.selected_discovery_revisions(id)`
- `selected_discovery_active_singleton_check` (c): `CHECK (singleton)`
- Index `selected_discovery_active_pkey`: `CREATE UNIQUE INDEX selected_discovery_active_pkey ON onmaru.selected_discovery_active USING btree (singleton)`

## onmaru.selected_discovery_approval_audit

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| content_id | character varying (varchar) | NO |  |
| action | character varying (varchar) | NO |  |
| actor | character varying (varchar) | NO |  |
| list_hash | character (bpchar) | YES |  |
| detail_hash | character (bpchar) | YES |  |
| evidence_ref | text (text) | YES |  |
| recorded_at | timestamp with time zone (timestamptz) | NO | now() |

- `selected_discovery_approval_audit_action_check` (c): `CHECK (action::text = ANY (ARRAY['APPROVE'::character varying, 'REVOKE'::character varying]::text[]))`
- `selected_discovery_approval_audit_pkey` (p): `PRIMARY KEY (id)`
- Index `selected_discovery_approval_audit_content_idx`: `CREATE INDEX selected_discovery_approval_audit_content_idx ON onmaru.selected_discovery_approval_audit USING btree (content_id, recorded_at)`
- Index `selected_discovery_approval_audit_pkey`: `CREATE UNIQUE INDEX selected_discovery_approval_audit_pkey ON onmaru.selected_discovery_approval_audit USING btree (id)`

## onmaru.selected_discovery_approvals

| Column | Type | Nullable | Default |
|---|---|---|---|
| content_id | character varying (varchar) | NO |  |
| list_hash | character (bpchar) | NO |  |
| detail_hash | character (bpchar) | NO |  |
| role | character varying (varchar) | NO |  |
| source_fingerprint | text (text) | NO |  |
| detail_reviewed | boolean (bool) | NO |  |
| rights_reviewed | boolean (bool) | NO |  |
| evidence_ref | text (text) | NO |  |
| approved_by | character varying (varchar) | NO |  |
| approved_at | timestamp with time zone (timestamptz) | NO |  |

- `selected_discovery_approvals_approved_by_check` (c): `CHECK (btrim(approved_by::text) <> ''::text)`
- `selected_discovery_approvals_detail_reviewed_check` (c): `CHECK (detail_reviewed)`
- `selected_discovery_approvals_evidence_ref_check` (c): `CHECK (btrim(evidence_ref) <> ''::text)`
- `selected_discovery_approvals_pkey` (p): `PRIMARY KEY (content_id)`
- `selected_discovery_approvals_rights_reviewed_check` (c): `CHECK (rights_reviewed)`
- `selected_discovery_approvals_source_fingerprint_check` (c): `CHECK (btrim(source_fingerprint) <> ''::text)`
- Index `selected_discovery_approvals_pkey`: `CREATE UNIQUE INDEX selected_discovery_approvals_pkey ON onmaru.selected_discovery_approvals USING btree (content_id)`

## onmaru.selected_discovery_candidates

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| content_id | character varying (varchar) | NO |  |
| raw | jsonb (jsonb) | NO |  |
| list_hash | character (bpchar) | NO |  |
| detail_hash | character (bpchar) | NO |  |
| hash_schema_version | character varying (varchar) | NO |  |
| policy_version | character varying (varchar) | NO |  |
| decision | character varying (varchar) | NO |  |
| role | character varying (varchar) | YES |  |
| reason_code | character varying (varchar) | NO |  |
| diff_status | character varying (varchar) | NO |  |
| modifiedtime | character varying (varchar) | YES |  |

- `selected_discovery_candidates_decision_check` (c): `CHECK (decision::text = ANY (ARRAY['INCLUDE'::character varying, 'REVIEW'::character varying, 'EXCLUDE'::character varying]::text[]))`
- `selected_discovery_candidates_diff_status_check` (c): `CHECK (diff_status::text = ANY (ARRAY['ADDED'::character varying, 'CHANGED'::character varying, 'UNCHANGED'::character varying, 'MISSING'::character varying]::text[]))`
- `selected_discovery_candidates_pkey` (p): `PRIMARY KEY (revision_id, content_id)`
- `selected_discovery_candidates_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.selected_discovery_revisions(id)`
- Index `selected_discovery_candidates_diff_idx`: `CREATE INDEX selected_discovery_candidates_diff_idx ON onmaru.selected_discovery_candidates USING btree (revision_id, diff_status)`
- Index `selected_discovery_candidates_pkey`: `CREATE UNIQUE INDEX selected_discovery_candidates_pkey ON onmaru.selected_discovery_candidates USING btree (revision_id, content_id)`

## onmaru.selected_discovery_checkpoints

| Column | Type | Nullable | Default |
|---|---|---|---|
| run_id | uuid (uuid) | NO |  |
| operation | character varying (varchar) | NO |  |
| filter_value | character varying (varchar) | NO |  |
| page_number | integer (int4) | NO |  |
| received | integer (int4) | NO |  |
| expected | integer (int4) | NO |  |
| candidate_count | integer (int4) | NO |  |
| quarantine_count | integer (int4) | NO |  |

- `selected_discovery_checkpoints_candidate_count_check` (c): `CHECK (candidate_count >= 0)`
- `selected_discovery_checkpoints_expected_check` (c): `CHECK (expected >= 0)`
- `selected_discovery_checkpoints_page_number_check` (c): `CHECK (page_number > 0)`
- `selected_discovery_checkpoints_pkey` (p): `PRIMARY KEY (run_id, operation, filter_value, page_number)`
- `selected_discovery_checkpoints_quarantine_count_check` (c): `CHECK (quarantine_count >= 0)`
- `selected_discovery_checkpoints_received_check` (c): `CHECK (received >= 0)`
- `selected_discovery_checkpoints_run_id_fkey` (f): `FOREIGN KEY (run_id) REFERENCES onmaru.selected_discovery_runs(id)`
- Index `selected_discovery_checkpoints_pkey`: `CREATE UNIQUE INDEX selected_discovery_checkpoints_pkey ON onmaru.selected_discovery_checkpoints USING btree (run_id, operation, filter_value, page_number)`

## onmaru.selected_discovery_public_items

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | NO |  |
| content_id | character varying (varchar) | NO |  |
| place_id | uuid (uuid) | NO |  |
| role | character varying (varchar) | NO |  |
| region_code | character varying (varchar) | YES |  |
| raw | jsonb (jsonb) | NO |  |

- `selected_discovery_public_items_pkey` (p): `PRIMARY KEY (revision_id, content_id)`
- `selected_discovery_public_items_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `selected_discovery_public_items_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.selected_discovery_revisions(id)`
- `selected_discovery_public_items_revision_id_place_id_key` (u): `UNIQUE (revision_id, place_id)`
- Index `selected_discovery_public_items_pkey`: `CREATE UNIQUE INDEX selected_discovery_public_items_pkey ON onmaru.selected_discovery_public_items USING btree (revision_id, content_id)`
- Index `selected_discovery_public_items_revision_id_place_id_key`: `CREATE UNIQUE INDEX selected_discovery_public_items_revision_id_place_id_key ON onmaru.selected_discovery_public_items USING btree (revision_id, place_id)`
- Index `selected_discovery_public_region_role_idx`: `CREATE INDEX selected_discovery_public_region_role_idx ON onmaru.selected_discovery_public_items USING btree (revision_id, region_code, role)`

## onmaru.selected_discovery_public_visible

| Column | Type | Nullable | Default |
|---|---|---|---|
| revision_id | uuid (uuid) | YES |  |
| content_id | character varying (varchar) | YES |  |
| place_id | uuid (uuid) | YES |  |
| role | character varying (varchar) | YES |  |
| region_code | character varying (varchar) | YES |  |
| raw | jsonb (jsonb) | YES |  |


## onmaru.selected_discovery_quarantines

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| revision_id | uuid (uuid) | NO |  |
| content_id | character varying (varchar) | YES |  |
| reason_code | character varying (varchar) | NO |  |
| decision | character varying (varchar) | NO |  |
| policy_reason | character varying (varchar) | NO |  |
| raw | jsonb (jsonb) | NO |  |

- `selected_discovery_quarantines_decision_check` (c): `CHECK (decision::text = ANY (ARRAY['INCLUDE'::character varying, 'REVIEW'::character varying, 'EXCLUDE'::character varying]::text[]))`
- `selected_discovery_quarantines_pkey` (p): `PRIMARY KEY (id)`
- `selected_discovery_quarantines_revision_id_fkey` (f): `FOREIGN KEY (revision_id) REFERENCES onmaru.selected_discovery_revisions(id)`
- Index `selected_discovery_quarantines_pkey`: `CREATE UNIQUE INDEX selected_discovery_quarantines_pkey ON onmaru.selected_discovery_quarantines USING btree (id)`
- Index `selected_discovery_quarantines_revision_idx`: `CREATE INDEX selected_discovery_quarantines_revision_idx ON onmaru.selected_discovery_quarantines USING btree (revision_id)`

## onmaru.selected_discovery_revisions

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| base_revision_id | uuid (uuid) | YES |  |
| status | character varying (varchar) | NO |  |
| policy_version | character varying (varchar) | NO |  |
| hash_schema_version | character varying (varchar) | NO |  |
| added_count | integer (int4) | NO |  |
| changed_count | integer (int4) | NO |  |
| unchanged_count | integer (int4) | NO |  |
| missing_count | integer (int4) | NO |  |
| quarantine_count | integer (int4) | NO |  |
| approved_count | integer (int4) | NO |  |
| detail_requests | integer (int4) | NO |  |
| counts_by_region | jsonb (jsonb) | NO |  |
| counts_by_role | jsonb (jsonb) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| published_at | timestamp with time zone (timestamptz) | YES |  |

- `selected_discovery_revisions_base_revision_id_fkey` (f): `FOREIGN KEY (base_revision_id) REFERENCES onmaru.selected_discovery_revisions(id)`
- `selected_discovery_revisions_id_fkey` (f): `FOREIGN KEY (id) REFERENCES onmaru.selected_discovery_runs(id)`
- `selected_discovery_revisions_pkey` (p): `PRIMARY KEY (id)`
- `selected_discovery_revisions_status_check` (c): `CHECK (status::text = ANY (ARRAY['STAGED'::character varying, 'PUBLISHED'::character varying]::text[]))`
- Index `selected_discovery_revisions_pkey`: `CREATE UNIQUE INDEX selected_discovery_revisions_pkey ON onmaru.selected_discovery_revisions USING btree (id)`

## onmaru.selected_discovery_runs

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| due_at | timestamp with time zone (timestamptz) | NO |  |
| status | character varying (varchar) | NO |  |
| detail_requests | integer (int4) | NO | 0 |
| failure_code | character varying (varchar) | YES |  |
| started_at | timestamp with time zone (timestamptz) | NO | now() |
| finished_at | timestamp with time zone (timestamptz) | YES |  |

- `selected_discovery_runs_detail_requests_check` (c): `CHECK (detail_requests >= 0)`
- `selected_discovery_runs_due_at_key` (u): `UNIQUE (due_at)`
- `selected_discovery_runs_pkey` (p): `PRIMARY KEY (id)`
- `selected_discovery_runs_status_check` (c): `CHECK (status::text = ANY (ARRAY['RUNNING'::character varying, 'STAGED'::character varying, 'PUBLISHED'::character varying, 'FAILED'::character varying]::text[]))`
- Index `selected_discovery_runs_due_at_key`: `CREATE UNIQUE INDEX selected_discovery_runs_due_at_key ON onmaru.selected_discovery_runs USING btree (due_at)`
- Index `selected_discovery_runs_pkey`: `CREATE UNIQUE INDEX selected_discovery_runs_pkey ON onmaru.selected_discovery_runs USING btree (id)`

## onmaru.stamp_activity_days

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| activity_date | date (date) | NO |  |
| source | text (text) | NO |  |
| source_id | text (text) | NO |  |
| occurred_at | timestamp with time zone (timestamptz) | NO |  |
| recorded_at | timestamp with time zone (timestamptz) | NO | now() |

- `stamp_activity_days_check` (c): `CHECK (activity_date = (occurred_at AT TIME ZONE 'Asia/Seoul'::text)::date)`
- `stamp_activity_days_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_activity_days_member_id_source_source_id_key` (u): `UNIQUE (member_id, source, source_id)`
- `stamp_activity_days_pkey` (p): `PRIMARY KEY (member_id, activity_date)`
- `stamp_activity_days_source_check` (c): `CHECK (source = ANY (ARRAY['CHECK_IN'::text, 'AUDIO_COMPLETE'::text, 'PLAN_CREATE'::text, 'REVIEW_CREATE'::text, 'DIARY_CREATE'::text, 'APP_VISIT'::text]))`
- `stamp_activity_days_source_id_check` (c): `CHECK (length(source_id) >= 1 AND length(source_id) <= 160)`
- Index `stamp_activity_days_member_id_source_source_id_key`: `CREATE UNIQUE INDEX stamp_activity_days_member_id_source_source_id_key ON onmaru.stamp_activity_days USING btree (member_id, source, source_id)`
- Index `stamp_activity_days_pkey`: `CREATE UNIQUE INDEX stamp_activity_days_pkey ON onmaru.stamp_activity_days USING btree (member_id, activity_date)`

## onmaru.stamp_awards

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| stamp_code | character varying (varchar) | NO |  |
| trigger_check_in_id | uuid (uuid) | NO |  |
| awarded_at | timestamp with time zone (timestamptz) | NO |  |

- `stamp_awards_check_in_fk` (f): `FOREIGN KEY (member_id, trigger_check_in_id) REFERENCES onmaru.stamp_check_ins(member_id, id) ON DELETE CASCADE`
- `stamp_awards_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_awards_member_stamp_uq` (u): `UNIQUE (member_id, stamp_code)`
- `stamp_awards_pkey` (p): `PRIMARY KEY (id)`
- `stamp_awards_stamp_code_fkey` (f): `FOREIGN KEY (stamp_code) REFERENCES onmaru.stamp_definitions(code)`
- Index `stamp_awards_member_awarded_idx`: `CREATE INDEX stamp_awards_member_awarded_idx ON onmaru.stamp_awards USING btree (member_id, awarded_at DESC, id DESC)`
- Index `stamp_awards_member_stamp_uq`: `CREATE UNIQUE INDEX stamp_awards_member_stamp_uq ON onmaru.stamp_awards USING btree (member_id, stamp_code)`
- Index `stamp_awards_pkey`: `CREATE UNIQUE INDEX stamp_awards_pkey ON onmaru.stamp_awards USING btree (id)`

## onmaru.stamp_check_ins

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| member_id | uuid (uuid) | NO |  |
| place_id | uuid (uuid) | NO |  |
| public_place_id | character varying (varchar) | NO |  |
| region_code | character varying (varchar) | NO |  |
| checked_in_at | timestamp with time zone (timestamptz) | NO |  |
| check_in_bucket | timestamp with time zone (timestamptz) | NO |  |
| distance_meters | integer (int4) | NO |  |
| accuracy_meters | integer (int4) | NO |  |

- `stamp_check_ins_accuracy_ck` (c): `CHECK (accuracy_meters > 0 AND accuracy_meters <= 100)`
- `stamp_check_ins_bucket_ck` (c): `CHECK (check_in_bucket = date_bin('00:15:00'::interval, checked_in_at, '2000-01-01 00:00:00+00'::timestamp with time zone))`
- `stamp_check_ins_distance_ck` (c): `CHECK (distance_meters >= 0 AND distance_meters <= 300)`
- `stamp_check_ins_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_check_ins_member_id_uq` (u): `UNIQUE (member_id, id)`
- `stamp_check_ins_member_place_bucket_uq` (u): `UNIQUE (member_id, place_id, check_in_bucket)`
- `stamp_check_ins_pkey` (p): `PRIMARY KEY (id)`
- `stamp_check_ins_place_id_fkey` (f): `FOREIGN KEY (place_id) REFERENCES onmaru.catalog_place_identity(id)`
- `stamp_check_ins_public_place_id_ck` (c): `CHECK (public_place_id::text ~ '^p-[a-z0-9]+(-[a-z0-9]+)*$'::text)`
- `stamp_check_ins_region_code_ck` (c): `CHECK (region_code::text ~ '^kr-[a-z0-9]+(?:-[a-z0-9]+)*$'::text)`
- `stamp_check_ins_verified_radius_ck` (c): `CHECK ((distance_meters - accuracy_meters) <= 200)`
- Index `stamp_check_ins_member_checked_idx`: `CREATE INDEX stamp_check_ins_member_checked_idx ON onmaru.stamp_check_ins USING btree (member_id, checked_in_at DESC, id DESC)`
- Index `stamp_check_ins_member_id_uq`: `CREATE UNIQUE INDEX stamp_check_ins_member_id_uq ON onmaru.stamp_check_ins USING btree (member_id, id)`
- Index `stamp_check_ins_member_place_bucket_uq`: `CREATE UNIQUE INDEX stamp_check_ins_member_place_bucket_uq ON onmaru.stamp_check_ins USING btree (member_id, place_id, check_in_bucket)`
- Index `stamp_check_ins_pkey`: `CREATE UNIQUE INDEX stamp_check_ins_pkey ON onmaru.stamp_check_ins USING btree (id)`

## onmaru.stamp_definitions

| Column | Type | Nullable | Default |
|---|---|---|---|
| code | character varying (varchar) | NO |  |
| name | character varying (varchar) | NO |  |
| description | text (text) | NO |  |
| condition_label | character varying (varchar) | NO |  |
| seal_text | character varying (varchar) | NO |  |
| icon_name | character varying (varchar) | NO |  |
| color | character varying (varchar) | NO |  |
| rarity | USER-DEFINED (stamp_rarity) | NO |  |
| condition_type | USER-DEFINED (stamp_condition_type) | NO |  |
| required_count | smallint (int2) | YES |  |
| region_group | character varying (varchar) | YES |  |
| sort_order | smallint (int2) | NO |  |
| active | boolean (bool) | NO | true |

- `stamp_definitions_code_ck` (c): `CHECK (code::text ~ '^stamp_[a-z0-9_]+$'::text)`
- `stamp_definitions_color_ck` (c): `CHECK (color::text ~ '^#[0-9a-fA-F]{6}$'::text)`
- `stamp_definitions_pkey` (p): `PRIMARY KEY (code)`
- `stamp_definitions_region_group_ck` (c): `CHECK (region_group IS NULL OR region_group::text ~ '^[A-Z_]+$'::text)`
- `stamp_definitions_required_count_ck` (c): `CHECK (condition_type = 'REGION_COUNT'::onmaru.stamp_condition_type AND required_count > 0 AND region_group IS NULL OR condition_type <> 'REGION_COUNT'::onmaru.stamp_condition_type AND required_count IS NULL)`
- `stamp_definitions_sort_order_key` (u): `UNIQUE (sort_order)`
- `stamp_definitions_text_ck` (c): `CHECK (btrim(name::text) <> ''::text AND btrim(description) <> ''::text AND btrim(condition_label::text) <> ''::text AND btrim(seal_text::text) <> ''::text AND btrim(icon_name::text) <> ''::text)`
- Index `stamp_definitions_pkey`: `CREATE UNIQUE INDEX stamp_definitions_pkey ON onmaru.stamp_definitions USING btree (code)`
- Index `stamp_definitions_sort_order_key`: `CREATE UNIQUE INDEX stamp_definitions_sort_order_key ON onmaru.stamp_definitions USING btree (sort_order)`

## onmaru.stamp_listening

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| session_id | uuid (uuid) | NO |  |
| story_id | text (text) | NO |  |
| position_seconds | integer (int4) | NO |  |
| started_at | timestamp with time zone (timestamptz) | NO |  |
| touched_at | timestamp with time zone (timestamptz) | NO |  |
| completed | boolean (bool) | NO | false |

- `stamp_listening_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_listening_pkey` (p): `PRIMARY KEY (member_id)`
- `stamp_listening_position_seconds_check` (c): `CHECK (position_seconds >= 0)`
- Index `stamp_listening_pkey`: `CREATE UNIQUE INDEX stamp_listening_pkey ON onmaru.stamp_listening USING btree (member_id)`

## onmaru.stamp_ranking_profiles

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| ranking_public_id | uuid (uuid) | YES |  |
| public_nickname | character varying (varchar) | YES |  |
| nickname_normalized | character varying (varchar) | YES |  |
| nickname_type | character varying (varchar) | YES |  |
| participating | boolean (bool) | NO | false |
| consented_at | timestamp with time zone (timestamptz) | YES |  |
| withdrawn_at | timestamp with time zone (timestamptz) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO |  |

- `stamp_ranking_profiles_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_ranking_profiles_nickname_ck` (c): `CHECK (public_nickname IS NULL OR public_nickname::text = btrim(public_nickname::text) AND char_length(public_nickname::text) >= 2 AND char_length(public_nickname::text) <= 20)`
- `stamp_ranking_profiles_pkey` (p): `PRIMARY KEY (member_id)`
- `stamp_ranking_profiles_state_ck` (c): `CHECK (participating AND ranking_public_id IS NOT NULL AND public_nickname IS NOT NULL AND nickname_normalized IS NOT NULL AND nickname_type IS NOT NULL AND nickname_type::text = 'GENERATED'::text AND consented_at IS NOT NULL AND withdrawn_at IS NULL OR NOT participating AND ranking_public_id IS NULL AND public_nickname IS NULL AND nickname_normalized IS NULL AND nickname_type IS NULL)`
- Index `stamp_ranking_profiles_nickname_uq`: `CREATE UNIQUE INDEX stamp_ranking_profiles_nickname_uq ON onmaru.stamp_ranking_profiles USING btree (nickname_normalized) WHERE participating`
- Index `stamp_ranking_profiles_participating_idx`: `CREATE INDEX stamp_ranking_profiles_participating_idx ON onmaru.stamp_ranking_profiles USING btree (member_id) WHERE participating`
- Index `stamp_ranking_profiles_pkey`: `CREATE UNIQUE INDEX stamp_ranking_profiles_pkey ON onmaru.stamp_ranking_profiles USING btree (member_id)`
- Index `stamp_ranking_profiles_public_id_uq`: `CREATE UNIQUE INDEX stamp_ranking_profiles_public_id_uq ON onmaru.stamp_ranking_profiles USING btree (ranking_public_id) WHERE participating`

## onmaru.stamp_region_rules

| Column | Type | Nullable | Default |
|---|---|---|---|
| stamp_code | character varying (varchar) | NO |  |
| region_code | character varying (varchar) | NO |  |

- `stamp_region_rules_code_ck` (c): `CHECK (region_code::text ~ '^kr-[a-z0-9]+(?:-[a-z0-9]+)*$'::text)`
- `stamp_region_rules_pkey` (p): `PRIMARY KEY (stamp_code, region_code)`
- `stamp_region_rules_stamp_code_fkey` (f): `FOREIGN KEY (stamp_code) REFERENCES onmaru.stamp_definitions(code)`
- Index `stamp_region_rules_pkey`: `CREATE UNIQUE INDEX stamp_region_rules_pkey ON onmaru.stamp_region_rules USING btree (stamp_code, region_code)`
- Index `stamp_region_rules_region_code_idx`: `CREATE INDEX stamp_region_rules_region_code_idx ON onmaru.stamp_region_rules USING btree (region_code, stamp_code)`

## onmaru.stamp_reward_claims

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| code | text (text) | NO |  |
| claimed_at | timestamp with time zone (timestamptz) | NO | now() |

- `stamp_reward_claims_code_fkey` (f): `FOREIGN KEY (code) REFERENCES onmaru.stamp_reward_definitions(code)`
- `stamp_reward_claims_member_id_fkey` (f): `FOREIGN KEY (member_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `stamp_reward_claims_pkey` (p): `PRIMARY KEY (member_id, code)`
- Index `stamp_reward_claims_pkey`: `CREATE UNIQUE INDEX stamp_reward_claims_pkey ON onmaru.stamp_reward_claims USING btree (member_id, code)`

## onmaru.stamp_reward_definitions

| Column | Type | Nullable | Default |
|---|---|---|---|
| code | text (text) | NO |  |
| days_required | integer (int4) | NO |  |
| slot | text (text) | NO |  |
| display_name | text (text) | NO |  |

- `stamp_reward_definitions_code_slot_key` (u): `UNIQUE (code, slot)`
- `stamp_reward_definitions_days_required_check` (c): `CHECK (days_required > 0)`
- `stamp_reward_definitions_days_required_key` (u): `UNIQUE (days_required)`
- `stamp_reward_definitions_pkey` (p): `PRIMARY KEY (code)`
- `stamp_reward_definitions_slot_check` (c): `CHECK (slot = ANY (ARRAY['PROFILE'::text, 'COVER'::text, 'POSTCARD'::text]))`
- Index `stamp_reward_definitions_code_slot_key`: `CREATE UNIQUE INDEX stamp_reward_definitions_code_slot_key ON onmaru.stamp_reward_definitions USING btree (code, slot)`
- Index `stamp_reward_definitions_days_required_key`: `CREATE UNIQUE INDEX stamp_reward_definitions_days_required_key ON onmaru.stamp_reward_definitions USING btree (days_required)`
- Index `stamp_reward_definitions_pkey`: `CREATE UNIQUE INDEX stamp_reward_definitions_pkey ON onmaru.stamp_reward_definitions USING btree (code)`

## onmaru.stamp_reward_equipment

| Column | Type | Nullable | Default |
|---|---|---|---|
| member_id | uuid (uuid) | NO |  |
| slot | text (text) | NO |  |
| code | text (text) | NO |  |
| applied_at | timestamp with time zone (timestamptz) | NO | now() |

- `stamp_reward_equipment_code_slot_fkey` (f): `FOREIGN KEY (code, slot) REFERENCES onmaru.stamp_reward_definitions(code, slot)`
- `stamp_reward_equipment_member_id_code_fkey` (f): `FOREIGN KEY (member_id, code) REFERENCES onmaru.stamp_reward_claims(member_id, code) ON DELETE CASCADE`
- `stamp_reward_equipment_pkey` (p): `PRIMARY KEY (member_id, slot)`
- `stamp_reward_equipment_slot_check` (c): `CHECK (slot = ANY (ARRAY['PROFILE'::text, 'COVER'::text]))`
- Index `stamp_reward_equipment_pkey`: `CREATE UNIQUE INDEX stamp_reward_equipment_pkey ON onmaru.stamp_reward_equipment USING btree (member_id, slot)`

## onmaru.tourapi_detail_snapshots

| Column | Type | Nullable | Default |
|---|---|---|---|
| content_id | character varying (varchar) | NO |  |
| content_type_id | character varying (varchar) | NO |  |
| category | character varying (varchar) | NO |  |
| status | character varying (varchar) | NO |  |
| overview_length | integer (int4) | NO | 0 |
| payload | jsonb (jsonb) | YES |  |
| intro_payload | jsonb (jsonb) | YES |  |
| info_payload | jsonb (jsonb) | YES |  |
| payload_sha256 | character varying (varchar) | YES |  |
| error_code | character varying (varchar) | YES |  |
| attempts | integer (int4) | NO | 0 |
| last_attempted_at | timestamp with time zone (timestamptz) | NO |  |
| fetched_at | timestamp with time zone (timestamptz) | YES |  |

- `tourapi_detail_snapshots_attempts_ck` (c): `CHECK (attempts >= 0)`
- `tourapi_detail_snapshots_info_array_ck` (c): `CHECK (info_payload IS NULL OR jsonb_typeof(info_payload) = 'array'::text)`
- `tourapi_detail_snapshots_intro_array_ck` (c): `CHECK (intro_payload IS NULL OR jsonb_typeof(intro_payload) = 'array'::text)`
- `tourapi_detail_snapshots_overview_length_ck` (c): `CHECK (overview_length >= 0)`
- `tourapi_detail_snapshots_payload_object_ck` (c): `CHECK (payload IS NULL OR jsonb_typeof(payload) = 'object'::text)`
- `tourapi_detail_snapshots_pkey` (p): `PRIMARY KEY (content_id)`
- `tourapi_detail_snapshots_status_ck` (c): `CHECK (status::text = ANY (ARRAY['OK'::character varying, 'FAILED'::character varying]::text[]))`
- Index `tourapi_detail_snapshots_attempted_idx`: `CREATE INDEX tourapi_detail_snapshots_attempted_idx ON onmaru.tourapi_detail_snapshots USING btree (last_attempted_at)`
- Index `tourapi_detail_snapshots_pkey`: `CREATE UNIQUE INDEX tourapi_detail_snapshots_pkey ON onmaru.tourapi_detail_snapshots USING btree (content_id)`

## onmaru.trip_custom_places

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| plan_id | uuid (uuid) | NO |  |
| name | character varying (varchar) | NO |  |
| kind | text (text) | NO |  |
| lat | numeric (numeric) | YES |  |
| lng | numeric (numeric) | YES |  |

- `trip_custom_places_check` (c): `CHECK ((lat IS NULL) = (lng IS NULL))`
- `trip_custom_places_check1` (c): `CHECK (lat >= '-90'::integer::numeric AND lat <= 90::numeric AND lng >= '-180'::integer::numeric AND lng <= 180::numeric)`
- `trip_custom_places_kind_check` (c): `CHECK (kind = ANY (ARRAY['HANOK'::text, 'FOOD'::text, 'CAFE'::text, 'STAY'::text, 'SIGHT'::text, 'OTHER'::text]))`
- `trip_custom_places_name_check` (c): `CHECK (btrim(name::text) <> ''::text)`
- `trip_custom_places_pkey` (p): `PRIMARY KEY (id)`
- `trip_custom_places_plan_id_fkey` (f): `FOREIGN KEY (plan_id) REFERENCES onmaru.trip_plans(id) ON DELETE CASCADE`
- `trip_custom_places_plan_id_id_key` (u): `UNIQUE (plan_id, id)`
- Index `trip_custom_places_pkey`: `CREATE UNIQUE INDEX trip_custom_places_pkey ON onmaru.trip_custom_places USING btree (id)`
- Index `trip_custom_places_plan_id_id_key`: `CREATE UNIQUE INDEX trip_custom_places_plan_id_id_key ON onmaru.trip_custom_places USING btree (plan_id, id)`

## onmaru.trip_days

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| plan_id | uuid (uuid) | NO |  |
| service_date | date (date) | NO |  |
| day_version | bigint (int8) | NO | 1 |

- `trip_days_day_version_check` (c): `CHECK (day_version > 0)`
- `trip_days_pkey` (p): `PRIMARY KEY (id)`
- `trip_days_plan_id_fkey` (f): `FOREIGN KEY (plan_id) REFERENCES onmaru.trip_plans(id) ON DELETE CASCADE`
- `trip_days_plan_id_id_key` (u): `UNIQUE (plan_id, id)`
- `trip_service_date_uk` (u): `UNIQUE (plan_id, service_date) DEFERRABLE`
- Index `trip_days_pkey`: `CREATE UNIQUE INDEX trip_days_pkey ON onmaru.trip_days USING btree (id)`
- Index `trip_days_plan_id_id_key`: `CREATE UNIQUE INDEX trip_days_plan_id_id_key ON onmaru.trip_days USING btree (plan_id, id)`
- Index `trip_service_date_uk`: `CREATE UNIQUE INDEX trip_service_date_uk ON onmaru.trip_days USING btree (plan_id, service_date)`

## onmaru.trip_events

| Column | Type | Nullable | Default |
|---|---|---|---|
| plan_id | uuid (uuid) | NO |  |
| revision | bigint (int8) | NO |  |
| op_id | uuid (uuid) | NO |  |
| actor_id | uuid (uuid) | YES |  |
| kind | text (text) | NO |  |
| request_fingerprint | bytea (bytea) | NO |  |
| receipt | jsonb (jsonb) | NO |  |
| changed_day_ids | ARRAY (_uuid) | NO |  |
| meta_changed | boolean (bool) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| published_at | timestamp with time zone (timestamptz) | YES |  |
| attempts | integer (int4) | NO | 0 |
| next_attempt_at | timestamp with time zone (timestamptz) | NO | now() |

- `trip_events_actor_id_fkey` (f): `FOREIGN KEY (actor_id) REFERENCES onmaru.identity_members(id) ON DELETE SET NULL`
- `trip_events_attempts_check` (c): `CHECK (attempts >= 0)`
- `trip_events_kind_check` (c): `CHECK (kind = ANY (ARRAY['create'::text, 'edit'::text, 'memo'::text]))`
- `trip_events_pkey` (p): `PRIMARY KEY (plan_id, revision)`
- `trip_events_plan_id_fkey` (f): `FOREIGN KEY (plan_id) REFERENCES onmaru.trip_plans(id) ON DELETE CASCADE`
- `trip_events_plan_id_op_id_key` (u): `UNIQUE (plan_id, op_id)`
- `trip_events_receipt_check` (c): `CHECK (jsonb_typeof(receipt) = 'object'::text)`
- `trip_events_revision_check` (c): `CHECK (revision > 0)`
- Index `trip_events_pkey`: `CREATE UNIQUE INDEX trip_events_pkey ON onmaru.trip_events USING btree (plan_id, revision)`
- Index `trip_events_plan_id_op_id_key`: `CREATE UNIQUE INDEX trip_events_plan_id_op_id_key ON onmaru.trip_events USING btree (plan_id, op_id)`
- Index `trip_pending_idx`: `CREATE INDEX trip_pending_idx ON onmaru.trip_events USING btree (next_attempt_at, plan_id, revision) WHERE (published_at IS NULL)`

## onmaru.trip_export_receipts

| Column | Type | Nullable | Default |
|---|---|---|---|
| owner_id | uuid (uuid) | NO |  |
| op_id | uuid (uuid) | NO |  |
| request_fingerprint | bytea (bytea) | NO |  |
| export_id | uuid (uuid) | NO |  |
| version | bigint (int8) | NO |  |

- `trip_export_receipts_export_id_version_fkey` (f): `FOREIGN KEY (export_id, version) REFERENCES onmaru.trip_export_versions(export_id, version) ON DELETE CASCADE`
- `trip_export_receipts_owner_id_export_id_fkey` (f): `FOREIGN KEY (owner_id, export_id) REFERENCES onmaru.trip_exports(owner_id, id) ON DELETE CASCADE`
- `trip_export_receipts_pkey` (p): `PRIMARY KEY (owner_id, op_id)`
- Index `trip_export_receipts_pkey`: `CREATE UNIQUE INDEX trip_export_receipts_pkey ON onmaru.trip_export_receipts USING btree (owner_id, op_id)`

## onmaru.trip_export_versions

| Column | Type | Nullable | Default |
|---|---|---|---|
| export_id | uuid (uuid) | NO |  |
| version | bigint (int8) | NO |  |
| source_revision | bigint (int8) | NO |  |
| schema_version | integer (int4) | NO |  |
| snapshot | jsonb (jsonb) | NO |  |
| created_at | timestamp with time zone (timestamptz) | NO | now() |

- `trip_export_versions_export_id_fkey` (f): `FOREIGN KEY (export_id) REFERENCES onmaru.trip_exports(id) ON DELETE CASCADE`
- `trip_export_versions_export_id_source_revision_key` (u): `UNIQUE (export_id, source_revision)`
- `trip_export_versions_pkey` (p): `PRIMARY KEY (export_id, version)`
- `trip_export_versions_schema_version_check` (c): `CHECK (schema_version > 0)`
- `trip_export_versions_snapshot_check` (c): `CHECK (jsonb_typeof(snapshot) = 'object'::text)`
- `trip_export_versions_source_revision_check` (c): `CHECK (source_revision > 0)`
- `trip_export_versions_version_check` (c): `CHECK (version > 0)`
- Index `trip_export_versions_export_id_source_revision_key`: `CREATE UNIQUE INDEX trip_export_versions_export_id_source_revision_key ON onmaru.trip_export_versions USING btree (export_id, source_revision)`
- Index `trip_export_versions_pkey`: `CREATE UNIQUE INDEX trip_export_versions_pkey ON onmaru.trip_export_versions USING btree (export_id, version)`

## onmaru.trip_exports

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| owner_id | uuid (uuid) | NO |  |
| source_plan_id | uuid (uuid) | NO |  |
| current_version | bigint (int8) | NO |  |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `trip_current_fk` (f): `FOREIGN KEY (id, current_version) REFERENCES onmaru.trip_export_versions(export_id, version) DEFERRABLE INITIALLY DEFERRED`
- `trip_exports_current_version_check` (c): `CHECK (current_version > 0)`
- `trip_exports_owner_id_fkey` (f): `FOREIGN KEY (owner_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `trip_exports_owner_id_id_key` (u): `UNIQUE (owner_id, id)`
- `trip_exports_owner_id_source_plan_id_key` (u): `UNIQUE (owner_id, source_plan_id)`
- `trip_exports_pkey` (p): `PRIMARY KEY (id)`
- Index `trip_exports_list_idx`: `CREATE INDEX trip_exports_list_idx ON onmaru.trip_exports USING btree (owner_id, updated_at DESC, id DESC)`
- Index `trip_exports_owner_id_id_key`: `CREATE UNIQUE INDEX trip_exports_owner_id_id_key ON onmaru.trip_exports USING btree (owner_id, id)`
- Index `trip_exports_owner_id_source_plan_id_key`: `CREATE UNIQUE INDEX trip_exports_owner_id_source_plan_id_key ON onmaru.trip_exports USING btree (owner_id, source_plan_id)`
- Index `trip_exports_pkey`: `CREATE UNIQUE INDEX trip_exports_pkey ON onmaru.trip_exports USING btree (id)`

## onmaru.trip_leases

| Column | Type | Nullable | Default |
|---|---|---|---|
| stop_id | uuid (uuid) | NO |  |
| holder_id | uuid (uuid) | NO |  |
| session_id | uuid (uuid) | NO |  |
| lease_id | uuid (uuid) | NO |  |
| expires_at | timestamp with time zone (timestamptz) | NO |  |

- `trip_leases_holder_id_fkey` (f): `FOREIGN KEY (holder_id) REFERENCES onmaru.identity_members(id) ON DELETE CASCADE`
- `trip_leases_lease_id_key` (u): `UNIQUE (lease_id)`
- `trip_leases_pkey` (p): `PRIMARY KEY (stop_id)`
- `trip_leases_session_id_fkey` (f): `FOREIGN KEY (session_id) REFERENCES onmaru.map_room_sessions(id) ON DELETE CASCADE`
- `trip_leases_stop_id_fkey` (f): `FOREIGN KEY (stop_id) REFERENCES onmaru.trip_stops(id) ON DELETE CASCADE`
- Index `trip_leases_expiry_idx`: `CREATE INDEX trip_leases_expiry_idx ON onmaru.trip_leases USING btree (expires_at)`
- Index `trip_leases_lease_id_key`: `CREATE UNIQUE INDEX trip_leases_lease_id_key ON onmaru.trip_leases USING btree (lease_id)`
- Index `trip_leases_pkey`: `CREATE UNIQUE INDEX trip_leases_pkey ON onmaru.trip_leases USING btree (stop_id)`
- Index `trip_leases_session_idx`: `CREATE INDEX trip_leases_session_idx ON onmaru.trip_leases USING btree (session_id)`

## onmaru.trip_legs

| Column | Type | Nullable | Default |
|---|---|---|---|
| day_id | uuid (uuid) | NO |  |
| from_stop_id | uuid (uuid) | NO |  |
| to_stop_id | uuid (uuid) | NO |  |
| mode | text (text) | NO |  |
| travel_min | integer (int4) | YES |  |

- `trip_legs_check` (c): `CHECK (from_stop_id <> to_stop_id)`
- `trip_legs_day_id_from_stop_id_fkey` (f): `FOREIGN KEY (day_id, from_stop_id) REFERENCES onmaru.trip_stops(day_id, id) ON DELETE CASCADE`
- `trip_legs_day_id_to_stop_id_fkey` (f): `FOREIGN KEY (day_id, to_stop_id) REFERENCES onmaru.trip_stops(day_id, id) ON DELETE CASCADE`
- `trip_legs_mode_check` (c): `CHECK (mode = ANY (ARRAY['WALK'::text, 'CAR'::text, 'TRANSIT'::text, 'BUS'::text, 'SUBWAY'::text]))`
- `trip_legs_pkey` (p): `PRIMARY KEY (from_stop_id)`
- `trip_legs_to_stop_id_key` (u): `UNIQUE (to_stop_id)`
- `trip_legs_travel_min_check` (c): `CHECK (travel_min >= 0 AND travel_min <= 1440)`
- Index `trip_legs_day_idx`: `CREATE INDEX trip_legs_day_idx ON onmaru.trip_legs USING btree (day_id)`
- Index `trip_legs_pkey`: `CREATE UNIQUE INDEX trip_legs_pkey ON onmaru.trip_legs USING btree (from_stop_id)`
- Index `trip_legs_to_stop_id_key`: `CREATE UNIQUE INDEX trip_legs_to_stop_id_key ON onmaru.trip_legs USING btree (to_stop_id)`

## onmaru.trip_memos

| Column | Type | Nullable | Default |
|---|---|---|---|
| stop_id | uuid (uuid) | NO |  |
| body | character varying (varchar) | YES |  |
| memo_version | bigint (int8) | NO |  |

- `trip_memos_body_check` (c): `CHECK (body IS NULL OR btrim(body::text) <> ''::text)`
- `trip_memos_memo_version_check` (c): `CHECK (memo_version > 0)`
- `trip_memos_pkey` (p): `PRIMARY KEY (stop_id)`
- `trip_memos_stop_id_fkey` (f): `FOREIGN KEY (stop_id) REFERENCES onmaru.trip_stops(id) ON DELETE CASCADE`
- Index `trip_memos_pkey`: `CREATE UNIQUE INDEX trip_memos_pkey ON onmaru.trip_memos USING btree (stop_id)`

## onmaru.trip_plans

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| room_id | uuid (uuid) | NO |  |
| room_kind | text (text) | YES |  |
| title | text (text) | NO |  |
| start_date | date (date) | NO |  |
| end_date | date (date) | NO |  |
| time_zone | text (text) | NO | 'Asia/Seoul'::text |
| palette | ARRAY (_text) | NO | ARRAY['TANGERINE'::text, 'INDIGO'::text, 'JADE'::text, 'PLUM'::text, 'OCHRE'::text, 'ROSE'::text, 'SEA'::text] |
| revision | bigint (int8) | NO | 1 |
| meta_version | bigint (int8) | NO | 1 |
| created_at | timestamp with time zone (timestamptz) | NO | now() |
| updated_at | timestamp with time zone (timestamptz) | NO | now() |

- `trip_plans_check` (c): `CHECK ((end_date - start_date) >= 0 AND (end_date - start_date) <= 59)`
- `trip_plans_meta_version_check` (c): `CHECK (meta_version > 0)`
- `trip_plans_palette_check` (c): `CHECK (cardinality(palette) = 7 AND array_ndims(palette) = 1 AND array_position(palette, NULL::text) IS NULL AND palette <@ ARRAY['TANGERINE'::text, 'INDIGO'::text, 'JADE'::text, 'PLUM'::text, 'OCHRE'::text, 'ROSE'::text, 'SEA'::text])`
- `trip_plans_pkey` (p): `PRIMARY KEY (id)`
- `trip_plans_revision_check` (c): `CHECK (revision > 0)`
- `trip_plans_room_id_key` (u): `UNIQUE (room_id)`
- `trip_plans_room_id_room_kind_fkey` (f): `FOREIGN KEY (room_id, room_kind) REFERENCES onmaru.map_rooms(id, room_kind) ON DELETE CASCADE`
- `trip_plans_time_zone_check` (c): `CHECK (time_zone = 'Asia/Seoul'::text)`
- `trip_plans_title_check` (c): `CHECK (btrim(title) <> ''::text)`
- Index `trip_plans_pkey`: `CREATE UNIQUE INDEX trip_plans_pkey ON onmaru.trip_plans USING btree (id)`
- Index `trip_plans_room_id_key`: `CREATE UNIQUE INDEX trip_plans_room_id_key ON onmaru.trip_plans USING btree (room_id)`

## onmaru.trip_stops

| Column | Type | Nullable | Default |
|---|---|---|---|
| id | uuid (uuid) | NO |  |
| plan_id | uuid (uuid) | NO |  |
| day_id | uuid (uuid) | NO |  |
| position | integer (int4) | NO |  |
| place_public_id | character varying (varchar) | YES |  |
| custom_place_id | uuid (uuid) | YES |  |
| catalog_revision_id | uuid (uuid) | YES |  |
| catalog_provider | text (text) | YES |  |
| catalog_category | text (text) | YES |  |
| catalog_data_as_of | date (date) | YES |  |
| catalog_name | text (text) | YES |  |
| catalog_lat | numeric (numeric) | YES |  |
| catalog_lng | numeric (numeric) | YES |  |
| stay_min | integer (int4) | NO |  |
| fixed_start_min | integer (int4) | YES |  |
| cost_krw | bigint (int8) | YES |  |
| stop_version | bigint (int8) | NO | 1 |

- `trip_catalog_source_ck` (c): `CHECK (place_public_id::text !~~ 'p-ext-%'::text)`
- `trip_snapshot_ck` (c): `CHECK (place_public_id IS NULL AND num_nonnulls(catalog_revision_id, catalog_provider, catalog_category, catalog_data_as_of) = 0 OR place_public_id IS NOT NULL AND catalog_revision_id IS NOT NULL AND catalog_data_as_of IS NOT NULL AND NULLIF(btrim(catalog_provider), ''::text) IS NOT NULL AND NULLIF(btrim(catalog_category), ''::text) IS NOT NULL)`
- `trip_stops_check` (c): `CHECK (num_nonnulls(place_public_id, custom_place_id) = 1)`
- `trip_stops_check1` (c): `CHECK (place_public_id IS NOT NULL AND catalog_name IS NOT NULL AND btrim(catalog_name) <> ''::text AND catalog_lat IS NOT NULL AND catalog_lng IS NOT NULL OR place_public_id IS NULL AND num_nonnulls(catalog_name, catalog_lat, catalog_lng) = 0)`
- `trip_stops_check2` (c): `CHECK (catalog_lat >= '-90'::integer::numeric AND catalog_lat <= 90::numeric AND catalog_lng >= '-180'::integer::numeric AND catalog_lng <= 180::numeric)`
- `trip_stops_cost_krw_check` (c): `CHECK (cost_krw >= 0 AND cost_krw <= 999999999)`
- `trip_stops_day_id_id_key` (u): `UNIQUE (day_id, id)`
- `trip_stops_day_id_position_key` (u): `UNIQUE (day_id, "position") DEFERRABLE INITIALLY DEFERRED`
- `trip_stops_fixed_start_min_check` (c): `CHECK (fixed_start_min >= 0 AND fixed_start_min <= 1439)`
- `trip_stops_pkey` (p): `PRIMARY KEY (id)`
- `trip_stops_place_public_id_fkey` (f): `FOREIGN KEY (place_public_id) REFERENCES onmaru.planner_catalog(public_id)`
- `trip_stops_plan_id_custom_place_id_fkey` (f): `FOREIGN KEY (plan_id, custom_place_id) REFERENCES onmaru.trip_custom_places(plan_id, id) DEFERRABLE INITIALLY DEFERRED`
- `trip_stops_plan_id_day_id_fkey` (f): `FOREIGN KEY (plan_id, day_id) REFERENCES onmaru.trip_days(plan_id, id) ON DELETE CASCADE`
- `trip_stops_position_check` (c): `CHECK ("position" > 0)`
- `trip_stops_stay_min_check` (c): `CHECK (stay_min >= 1 AND stay_min <= 1440)`
- `trip_stops_stop_version_check` (c): `CHECK (stop_version > 0)`
- Index `trip_stops_catalog_idx`: `CREATE INDEX trip_stops_catalog_idx ON onmaru.trip_stops USING btree (place_public_id) WHERE (place_public_id IS NOT NULL)`
- Index `trip_stops_custom_idx`: `CREATE INDEX trip_stops_custom_idx ON onmaru.trip_stops USING btree (plan_id, custom_place_id) WHERE (custom_place_id IS NOT NULL)`
- Index `trip_stops_day_id_id_key`: `CREATE UNIQUE INDEX trip_stops_day_id_id_key ON onmaru.trip_stops USING btree (day_id, id)`
- Index `trip_stops_day_id_position_key`: `CREATE UNIQUE INDEX trip_stops_day_id_position_key ON onmaru.trip_stops USING btree (day_id, "position")`
- Index `trip_stops_pkey`: `CREATE UNIQUE INDEX trip_stops_pkey ON onmaru.trip_stops USING btree (id)`

## onmaru.web_idempotency_receipts

| Column | Type | Nullable | Default |
|---|---|---|---|
| subject_id | character varying (varchar) | NO |  |
| idempotency_key | uuid (uuid) | NO |  |
| method | character varying (varchar) | NO |  |
| path | character varying (varchar) | NO |  |
| payload_fingerprint | character varying (varchar) | NO |  |
| response_status | integer (int4) | NO |  |
| response_headers | jsonb (jsonb) | NO | '{}'::jsonb |
| response_body | jsonb (jsonb) | YES |  |
| created_at | timestamp with time zone (timestamptz) | NO |  |

- `web_idempotency_receipts_headers_object_ck` (c): `CHECK (jsonb_typeof(response_headers) = 'object'::text)`
- `web_idempotency_receipts_pkey` (p): `PRIMARY KEY (subject_id, idempotency_key, method, path)`
- `web_idempotency_receipts_status_ck` (c): `CHECK (response_status >= 100 AND response_status <= 599)`
- Index `web_idempotency_receipts_pkey`: `CREATE UNIQUE INDEX web_idempotency_receipts_pkey ON onmaru.web_idempotency_receipts USING btree (subject_id, idempotency_key, method, path)`

## views

```json
[
  {
    "definition": " SELECT id,\n    token_hash,\n    expires_at\n   FROM onmaru.identity_guests\n  WHERE ((revoked_at IS NULL) AND (expires_at > CURRENT_TIMESTAMP));",
    "schemaname": "onmaru",
    "viewname": "identity_valid_guests"
  },
  {
    "definition": " SELECT state_hash,\n    guest_id,\n    browser_nonce_hash,\n    exploration_id,\n    provider,\n    return_path,\n    expires_at\n   FROM onmaru.identity_oauth_states\n  WHERE ((consumed_at IS NULL) AND (expires_at > CURRENT_TIMESTAMP));",
    "schemaname": "onmaru",
    "viewname": "identity_valid_oauth_states"
  },
  {
    "definition": " SELECT token_hash,\n    member_id,\n    created_at,\n    last_seen_at,\n    absolute_expires_at\n   FROM onmaru.identity_sessions\n  WHERE ((revoked_at IS NULL) AND (absolute_expires_at > CURRENT_TIMESTAMP));",
    "schemaname": "onmaru",
    "viewname": "identity_valid_sessions"
  },
  {
    "definition": " SELECT label.batch_id,\n    label.content_id,\n    label.source_hash,\n    label.decision,\n    label.reason_code,\n    label.role,\n    label.research_status,\n    label.label\n   FROM ((onmaru.k_content_label_active active\n     JOIN onmaru.k_content_label_batches batch ON (((batch.id = active.batch_id) AND ((batch.status)::text = 'PUBLISHED'::text))))\n     JOIN onmaru.k_content_candidate_labels label ON ((label.batch_id = active.batch_id)));",
    "schemaname": "onmaru",
    "viewname": "k_content_active_candidate_labels"
  },
  {
    "definition": " SELECT r.id,\n    r.place_id,\n    r.k_content_id,\n    r.relation_type,\n    r.verified_at\n   FROM (onmaru.k_content_place_relations r\n     JOIN onmaru.k_contents w ON ((w.id = r.k_content_id)))\n  WHERE (((r.status)::text = ANY ((ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying])::text[])) AND ((w.status)::text = ANY ((ARRAY['AUTO_VERIFIED'::character varying, 'HUMAN_VERIFIED'::character varying])::text[])) AND (EXISTS ( SELECT 1\n           FROM onmaru.k_content_relation_evidence e\n          WHERE ((e.relation_id = r.id) AND ((e.status)::text = 'VERIFIED'::text)))));",
    "schemaname": "onmaru",
    "viewname": "k_content_public_relations"
  },
  {
    "definition": " SELECT p.revision_id,\n    p.content_id,\n    p.place_id,\n    p.role,\n    p.region_code,\n    p.raw\n   FROM (((onmaru.selected_discovery_active active\n     JOIN onmaru.selected_discovery_public_items p ON ((p.revision_id = active.revision_id)))\n     JOIN onmaru.selected_discovery_candidates c ON (((c.revision_id = p.revision_id) AND ((c.content_id)::text = (p.content_id)::text))))\n     JOIN onmaru.selected_discovery_approvals approval ON (((approval.content_id)::text = (p.content_id)::text)))\n  WHERE (((c.decision)::text = 'INCLUDE'::text) AND ((c.diff_status)::text <> 'MISSING'::text) AND (c.list_hash = approval.list_hash) AND (c.detail_hash = approval.detail_hash) AND ((p.role)::text = (approval.role)::text) AND approval.detail_reviewed AND approval.rights_reviewed AND (btrim(approval.evidence_ref) <> ''::text));",
    "schemaname": "onmaru",
    "viewname": "selected_discovery_public_visible"
  }
]
```

## enums

```json
[
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "audio_status"
  },
  {
    "enumlabel": "HIDDEN",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "audio_status"
  },
  {
    "enumlabel": "DELETED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "audio_status"
  },
  {
    "enumlabel": "STAGING",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "catalog_dataset_status"
  },
  {
    "enumlabel": "READY",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "catalog_dataset_status"
  },
  {
    "enumlabel": "PUBLISHED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "catalog_dataset_status"
  },
  {
    "enumlabel": "FAILED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "catalog_dataset_status"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "catalog_place_status"
  },
  {
    "enumlabel": "HIDDEN",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "catalog_place_status"
  },
  {
    "enumlabel": "DELETED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "catalog_place_status"
  },
  {
    "enumlabel": "SIDO",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "catalog_region_level"
  },
  {
    "enumlabel": "SIGUNGU",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "catalog_region_level"
  },
  {
    "enumlabel": "OPEN",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "community_report_status"
  },
  {
    "enumlabel": "RESOLVED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "community_report_status"
  },
  {
    "enumlabel": "DISMISSED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "community_report_status"
  },
  {
    "enumlabel": "PUBLISHED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "community_review_status"
  },
  {
    "enumlabel": "HIDDEN",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "community_review_status"
  },
  {
    "enumlabel": "REMOVED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "community_review_status"
  },
  {
    "enumlabel": "DELETED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "community_review_status"
  },
  {
    "enumlabel": "PIN",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "content_tag_override_action"
  },
  {
    "enumlabel": "HIDE",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "content_tag_override_action"
  },
  {
    "enumlabel": "PLACE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "content_tag_override_target"
  },
  {
    "enumlabel": "ODII_STORY",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "content_tag_override_target"
  },
  {
    "enumlabel": "GENERATED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "content_tag_source"
  },
  {
    "enumlabel": "PINNED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "content_tag_source"
  },
  {
    "enumlabel": "OPERATOR",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "content_tag_source"
  },
  {
    "enumlabel": "PENDING",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "datalab_region_mapping_status"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "datalab_region_mapping_status"
  },
  {
    "enumlabel": "REJECTED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "datalab_region_mapping_status"
  },
  {
    "enumlabel": "PENDING",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "discovery_proposal_status"
  },
  {
    "enumlabel": "APPLIED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "discovery_proposal_status"
  },
  {
    "enumlabel": "DISMISSED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "discovery_proposal_status"
  },
  {
    "enumlabel": "INVALIDATED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "discovery_proposal_status"
  },
  {
    "enumlabel": "QUEUED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "discovery_run_status"
  },
  {
    "enumlabel": "RUNNING",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "discovery_run_status"
  },
  {
    "enumlabel": "COMPLETED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "discovery_run_status"
  },
  {
    "enumlabel": "FAILED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "discovery_run_status"
  },
  {
    "enumlabel": "CANCELLED",
    "enumsortorder": 5.0,
    "schema_name": "onmaru",
    "typname": "discovery_run_status"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "identity_admin_account_status"
  },
  {
    "enumlabel": "SUSPENDED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "identity_admin_account_status"
  },
  {
    "enumlabel": "DISABLED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "identity_admin_account_status"
  },
  {
    "enumlabel": "ADMIN",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "identity_admin_role"
  },
  {
    "enumlabel": "EDITOR",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "identity_admin_role"
  },
  {
    "enumlabel": "REQUESTED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "identity_deletion_status"
  },
  {
    "enumlabel": "COMPLETED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "identity_deletion_status"
  },
  {
    "enumlabel": "FAILED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "identity_deletion_status"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "identity_member_sanction_status"
  },
  {
    "enumlabel": "REVOKED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "identity_member_sanction_status"
  },
  {
    "enumlabel": "EXPIRED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "identity_member_sanction_status"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "identity_member_status"
  },
  {
    "enumlabel": "DELETING",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "identity_member_status"
  },
  {
    "enumlabel": "PLACE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "journey_saved_resource_type"
  },
  {
    "enumlabel": "ODII_STORY",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "journey_saved_resource_type"
  },
  {
    "enumlabel": "ROOM_CREATED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "INVITE_ISSUED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "INVITE_REVOKED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "MEMBER_JOINED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "PIN_ADDED",
    "enumsortorder": 5.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "PIN_REMOVED",
    "enumsortorder": 6.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "ROOM_CLOSED",
    "enumsortorder": 7.0,
    "schema_name": "onmaru",
    "typname": "map_room_event_type"
  },
  {
    "enumlabel": "OWNER",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "map_room_role"
  },
  {
    "enumlabel": "MEMBER",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "map_room_role"
  },
  {
    "enumlabel": "ACTIVE",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "map_room_status"
  },
  {
    "enumlabel": "CLOSED",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "map_room_status"
  },
  {
    "enumlabel": "QUEUED",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "operations_sync_run_status"
  },
  {
    "enumlabel": "RUNNING",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "operations_sync_run_status"
  },
  {
    "enumlabel": "SUCCEEDED",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "operations_sync_run_status"
  },
  {
    "enumlabel": "FAILED",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "operations_sync_run_status"
  },
  {
    "enumlabel": "ABANDONED",
    "enumsortorder": 5.0,
    "schema_name": "onmaru",
    "typname": "operations_sync_run_status"
  },
  {
    "enumlabel": "REGION_VISIT",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "stamp_condition_type"
  },
  {
    "enumlabel": "NIGHT_VISIT",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "stamp_condition_type"
  },
  {
    "enumlabel": "REGION_COUNT",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "stamp_condition_type"
  },
  {
    "enumlabel": "COMMON",
    "enumsortorder": 1.0,
    "schema_name": "onmaru",
    "typname": "stamp_rarity"
  },
  {
    "enumlabel": "REGIONAL",
    "enumsortorder": 2.0,
    "schema_name": "onmaru",
    "typname": "stamp_rarity"
  },
  {
    "enumlabel": "RARE",
    "enumsortorder": 3.0,
    "schema_name": "onmaru",
    "typname": "stamp_rarity"
  },
  {
    "enumlabel": "LEGENDARY",
    "enumsortorder": 4.0,
    "schema_name": "onmaru",
    "typname": "stamp_rarity"
  }
]
```

## extensions

```json
[
  {
    "extname": "btree_gist",
    "extversion": "1.7"
  },
  {
    "extname": "pgcrypto",
    "extversion": "1.3"
  },
  {
    "extname": "plpgsql",
    "extversion": "1.0"
  },
  {
    "extname": "postgis",
    "extversion": "3.5.7"
  }
]
```
