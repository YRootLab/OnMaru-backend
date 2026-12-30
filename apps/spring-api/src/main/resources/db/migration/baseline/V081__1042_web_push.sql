-- #1042 Device ownership and retryable, bounded notification delivery
CREATE TABLE onmaru.push_devices (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 member_id uuid NOT NULL REFERENCES onmaru.identity_members(id) ON DELETE CASCADE,
 endpoint varchar(1800) NOT NULL UNIQUE,
 p256dh varchar(87) NOT NULL,
 auth_secret varchar(22) NOT NULL,
 subscribed_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX push_devices_member ON onmaru.push_devices(member_id);

CREATE TABLE onmaru.push_outbox (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 device_id uuid NOT NULL REFERENCES onmaru.push_devices(id) ON DELETE CASCADE,
 topic text NOT NULL CHECK(topic IN ('weekly','festival','review','departure','edit')),
 event_key text NOT NULL,
 available_at timestamptz NOT NULL DEFAULT now(),
 expires_at timestamptz NOT NULL,
 attempts int NOT NULL DEFAULT 0,
 result text CHECK(result IN ('sent','failed')),
 UNIQUE(device_id,topic,event_key)
);
CREATE INDEX push_due ON onmaru.push_outbox(available_at) WHERE result IS NULL;
CREATE INDEX push_cleanup ON onmaru.push_outbox(expires_at);
