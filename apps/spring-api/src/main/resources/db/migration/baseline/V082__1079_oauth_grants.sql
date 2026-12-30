-- #1079 탈퇴 후 제공자 토큰 폐기용 암호문
SET LOCAL lock_timeout = '2s';
SET LOCAL statement_timeout = '15s';
CREATE TABLE onmaru.identity_oauth_grants (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    member_id uuid NOT NULL REFERENCES onmaru.identity_members(id),
    provider text NOT NULL CHECK (provider IN ('GOOGLE','NAVER','APPLE')),
    ciphertext bytea NOT NULL,
    retry_at timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    fingerprint bytea NOT NULL,
    UNIQUE (member_id, provider, fingerprint)
);
