-- ====================================================================
-- Rollback Warmth Reviews 2000 Seed & Test Review Script (Issues #765, #1111)
-- Safely removes:
--   1) 2,000 seeded reviews (54500700-0000-4000-9000-000000000501 ~ 2500)
--   2) 1 test review (00000000-0000-0000-0000-000000000002) while preserving its author
--   3) 150 virtual members and profiles (54500700-0000-4000-8000-000000000056 ~ 0205)
-- Handles V007 FK dependents (likes, reports, moderation_actions) before review deletion.
-- ====================================================================
\set ON_ERROR_STOP on
BEGIN;

-- 1. Delete V007 FK dependents referencing target reviews or virtual members
DELETE FROM onmaru.community_review_likes
WHERE (review_id >= '54500700-0000-4000-9000-000000000501'::uuid
       AND review_id <= '54500700-0000-4000-9000-000000002500'::uuid)
   OR review_id = '00000000-0000-0000-0000-000000000002'::uuid
   OR (member_id >= '54500700-0000-4000-8000-000000000056'::uuid
       AND member_id <= '54500700-0000-4000-8000-000000000205'::uuid);

DELETE FROM onmaru.community_review_reports
WHERE (review_id >= '54500700-0000-4000-9000-000000000501'::uuid
       AND review_id <= '54500700-0000-4000-9000-000000002500'::uuid)
   OR review_id = '00000000-0000-0000-0000-000000000002'::uuid
   OR (reporter_member_id >= '54500700-0000-4000-8000-000000000056'::uuid
       AND reporter_member_id <= '54500700-0000-4000-8000-000000000205'::uuid);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM onmaru.community_review_moderation_actions
        WHERE (review_id >= '54500700-0000-4000-9000-000000000501'::uuid
               AND review_id <= '54500700-0000-4000-9000-000000002500'::uuid)
           OR review_id = '00000000-0000-0000-0000-000000000002'::uuid
    ) THEN
        ALTER TABLE onmaru.community_review_moderation_actions
            DISABLE TRIGGER community_review_moderation_actions_append_only_trg;

        DELETE FROM onmaru.community_review_moderation_actions
        WHERE (review_id >= '54500700-0000-4000-9000-000000000501'::uuid
               AND review_id <= '54500700-0000-4000-9000-000000002500'::uuid)
           OR review_id = '00000000-0000-4000-0000-000000000002'::uuid;

        ALTER TABLE onmaru.community_review_moderation_actions
            ENABLE TRIGGER community_review_moderation_actions_append_only_trg;
    END IF;
END
$$;

-- 2. Delete 2,000 seeded reviews and 1 test review (preserve test review author account)
DELETE FROM onmaru.community_visit_reviews
WHERE (id >= '54500700-0000-4000-9000-000000000501'::uuid
       AND id <= '54500700-0000-4000-9000-000000002500'::uuid)
   OR id = '00000000-0000-0000-0000-000000000002'::uuid;

-- 3. Delete 150 virtual members and profiles
DELETE FROM onmaru.identity_member_profiles
WHERE member_id >= '54500700-0000-4000-8000-000000000056'::uuid
  AND member_id <= '54500700-0000-4000-8000-000000000205'::uuid;

DELETE FROM onmaru.identity_members
WHERE id >= '54500700-0000-4000-8000-000000000056'::uuid
  AND id <= '54500700-0000-4000-8000-000000000205'::uuid;

SELECT
    (SELECT count(*) FROM onmaru.community_visit_reviews
     WHERE id >= '54500700-0000-4000-9000-000000000501'::uuid
       AND id <= '54500700-0000-4000-9000-000000002500'::uuid) AS remaining_seeded_reviews_in_range,
    (SELECT count(*) FROM onmaru.community_visit_reviews
     WHERE id = '00000000-0000-0000-0000-000000000002'::uuid) AS remaining_test_review_0002,
    (SELECT count(*) FROM onmaru.identity_members
     WHERE id >= '54500700-0000-4000-8000-000000000056'::uuid
       AND id <= '54500700-0000-4000-8000-000000000205'::uuid) AS remaining_virtual_members_in_range;

COMMIT;
