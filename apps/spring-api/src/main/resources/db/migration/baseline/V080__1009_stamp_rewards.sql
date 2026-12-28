-- #1009 Activity dates are determined by the server, Asia/Seoul.
CREATE TABLE onmaru.stamp_activity_days (
  member_id uuid NOT NULL REFERENCES onmaru.identity_members(id) ON DELETE CASCADE,
  activity_date date NOT NULL,
  source text NOT NULL CHECK (source IN ('CHECK_IN','AUDIO_COMPLETE','PLAN_CREATE','REVIEW_CREATE','DIARY_CREATE')),
  source_id text NOT NULL CHECK (length(source_id) BETWEEN 1 AND 160),
  occurred_at timestamptz NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (member_id, activity_date),
  UNIQUE (member_id, source, source_id),
  CHECK (activity_date = (occurred_at AT TIME ZONE 'Asia/Seoul')::date)
);

CREATE TABLE onmaru.stamp_reward_definitions (
  code text PRIMARY KEY,
  days_required integer NOT NULL UNIQUE CHECK (days_required > 0),
  slot text NOT NULL CHECK (slot IN ('PROFILE','COVER','POSTCARD')),
  display_name text NOT NULL,
  UNIQUE (code, slot)
);
INSERT INTO onmaru.stamp_reward_definitions VALUES
  ('smile_profile',30,'PROFILE','눈웃음온이 프로필'),
  ('hanok_cover',90,'COVER','한옥마을 수결첩 표지'),
  ('travel_postcard',120,'POSTCARD','온이의 풍류 여행 엽서');

CREATE TABLE onmaru.stamp_reward_claims (
  member_id uuid NOT NULL REFERENCES onmaru.identity_members(id) ON DELETE CASCADE,
  code text NOT NULL REFERENCES onmaru.stamp_reward_definitions(code),
  claimed_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (member_id, code)
);
CREATE TABLE onmaru.stamp_reward_equipment (
  member_id uuid NOT NULL,
  slot text NOT NULL CHECK (slot IN ('PROFILE','COVER')),
  code text NOT NULL,
  applied_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (member_id, slot),
  FOREIGN KEY (member_id, code) REFERENCES onmaru.stamp_reward_claims(member_id, code) ON DELETE CASCADE,
  FOREIGN KEY (code, slot) REFERENCES onmaru.stamp_reward_definitions(code, slot)
);

CREATE TABLE onmaru.stamp_listening (
  member_id uuid PRIMARY KEY REFERENCES onmaru.identity_members(id) ON DELETE CASCADE,
  session_id uuid NOT NULL,
  story_id text NOT NULL,
  position_seconds integer NOT NULL CHECK (position_seconds >= 0),
  started_at timestamptz NOT NULL,
  touched_at timestamptz NOT NULL,
  completed boolean NOT NULL DEFAULT false
);

CREATE FUNCTION onmaru.stamp_credit_day(who uuid, kind text, original text, at_time timestamptz)
RETURNS void LANGUAGE sql AS $$
  INSERT INTO onmaru.stamp_activity_days(member_id, activity_date, source, source_id, occurred_at)
  VALUES (who, (at_time AT TIME ZONE 'Asia/Seoul')::date, kind, original, at_time)
  ON CONFLICT DO NOTHING;
$$;

CREATE FUNCTION onmaru.stamp_activity_insert() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  owner_key uuid;
BEGIN
  CASE TG_TABLE_NAME
    WHEN 'stamp_check_ins' THEN
      PERFORM onmaru.stamp_credit_day(NEW.member_id,'CHECK_IN',NEW.id::text,NEW.checked_in_at);
    WHEN 'community_visit_reviews' THEN
      IF NEW.status='PUBLISHED' THEN
        PERFORM onmaru.stamp_credit_day(NEW.member_id,'REVIEW_CREATE',NEW.id::text,NEW.created_at);
      END IF;
    WHEN 'trip_export_versions' THEN
      IF NEW.version=1 THEN
        SELECT e.owner_id INTO owner_key FROM onmaru.trip_exports e
        WHERE e.id=NEW.export_id AND EXISTS
          (SELECT FROM onmaru.trip_stops s WHERE s.plan_id=e.source_plan_id);
        IF FOUND THEN
          PERFORM onmaru.stamp_credit_day(owner_key,'PLAN_CREATE',NEW.export_id::text,NEW.created_at);
        END IF;
      END IF;
    WHEN 'diary_jobs' THEN
      IF NEW.state='SUCCEEDED' AND NOT EXISTS
        (SELECT FROM onmaru.diary_jobs j WHERE j.export_id=NEW.export_id
          AND j.id<>NEW.id AND j.state='SUCCEEDED') THEN
        PERFORM onmaru.stamp_credit_day(NEW.owner_id,'DIARY_CREATE',NEW.export_id::text,statement_timestamp());
      END IF;
  END CASE;
  RETURN NEW;
END $$;

CREATE TRIGGER stamp_record_check_in AFTER INSERT ON onmaru.stamp_check_ins
  FOR EACH ROW EXECUTE FUNCTION onmaru.stamp_activity_insert();
CREATE TRIGGER stamp_record_review AFTER INSERT ON onmaru.community_visit_reviews
  FOR EACH ROW EXECUTE FUNCTION onmaru.stamp_activity_insert();

-- #1008 is independently deliverable. Do not create or own planner tables here.
DO $$
BEGIN
  IF to_regclass('onmaru.trip_export_versions') IS NOT NULL THEN
    CREATE TRIGGER stamp_record_export AFTER INSERT ON onmaru.trip_export_versions
      FOR EACH ROW EXECUTE FUNCTION onmaru.stamp_activity_insert();
    CREATE TRIGGER stamp_record_diary AFTER INSERT OR UPDATE OF state ON onmaru.diary_jobs
      FOR EACH ROW EXECUTE FUNCTION onmaru.stamp_activity_insert();
  END IF;
END $$;

INSERT INTO onmaru.stamp_activity_days(member_id,activity_date,source,source_id,occurred_at)
SELECT DISTINCT ON (member_id, (checked_in_at AT TIME ZONE 'Asia/Seoul')::date)
  member_id, (checked_in_at AT TIME ZONE 'Asia/Seoul')::date, 'CHECK_IN', id::text, checked_in_at
FROM onmaru.stamp_check_ins
ORDER BY member_id, (checked_in_at AT TIME ZONE 'Asia/Seoul')::date, checked_in_at, id
ON CONFLICT DO NOTHING;
