-- onmaru-checksum: conversation-context-v071-20261202
-- #896: bounded typed conversation context; raw dialogue is never persisted or sent.
ALTER TABLE onmaru.discovery_explorations
    ADD COLUMN IF NOT EXISTS need_state jsonb NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS shown_place_ids jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE onmaru.discovery_turns
    ADD COLUMN IF NOT EXISTS need_state jsonb;
ALTER TABLE onmaru.discovery_explorations
    ADD CONSTRAINT discovery_explorations_need_state_object_ck CHECK (jsonb_typeof(need_state) = 'object'),
    ADD CONSTRAINT discovery_explorations_shown_place_ids_array_ck CHECK (jsonb_typeof(shown_place_ids) = 'array');
INSERT INTO onmaru_registry.migration_version_reservations(version,reserved_for,issue_number,description)
VALUES ('071','JOURNEY_CONVERSATION_CONTEXT',896,'Bounded typed need state, shown places, and per-turn context');
