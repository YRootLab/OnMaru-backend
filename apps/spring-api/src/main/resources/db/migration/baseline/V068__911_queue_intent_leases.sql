-- onmaru-checksum: journey-queue-intent-leases-v068-20261202
ALTER TABLE onmaru.journey_queue_intents
    ADD COLUMN IF NOT EXISTS lease_owner varchar(128);
CREATE INDEX IF NOT EXISTS journey_queue_intents_lease_idx
    ON onmaru.journey_queue_intents(state, lease_until, lease_owner);
