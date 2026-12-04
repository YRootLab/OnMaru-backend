-- onmaru-checksum: member-onboarding-v072-20261205
-- Issue: #844 회원 온보딩 완료 여부 서버 저장.
-- Flyway PostgreSQL transaction holds the ALTER TABLE ACCESS EXCLUSIVE lock
-- through backfill: inserts waiting on this migration use DEFAULT false after commit.
ALTER TABLE onmaru.identity_member_profiles
    ADD COLUMN onboarding_completed boolean NOT NULL DEFAULT false;

-- Grandfather all pre-existing profiles; timestamps and asset defaults are not
-- evidence of explicit onboarding (V042 also changed timestamps automatically).
UPDATE onmaru.identity_member_profiles SET onboarding_completed = true;

COMMENT ON COLUMN onmaru.identity_member_profiles.onboarding_completed IS
    'New members start false; successful profile PATCH sets true atomically; pre-V072 profiles are grandfathered';

INSERT INTO onmaru_registry.migration_version_reservations (
    version, reserved_for, issue_number, description
) VALUES (
    '072', 'MEMBER_ONBOARDING', 844,
    '회원 온보딩 상태 저장 및 기존 회원 완료 인정'
) ON CONFLICT (version) DO UPDATE
SET reserved_for = EXCLUDED.reserved_for,
    issue_number = EXCLUDED.issue_number,
    description = EXCLUDED.description;
