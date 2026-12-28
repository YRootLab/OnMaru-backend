-- Disposable test DB with #1008 V075–079 and #1009 V080 only. Never run on production.
BEGIN;
SET LOCAL search_path=onmaru,public;
DO $$
DECLARE
  u uuid := gen_random_uuid();
  room uuid := gen_random_uuid();
  plan uuid := gen_random_uuid();
  day_id uuid := gen_random_uuid();
  cp uuid := gen_random_uuid();
  ex uuid := gen_random_uuid();
  job uuid := gen_random_uuid();
  month_start date := date_trunc('month',now() AT TIME ZONE 'Asia/Seoul')::date;
BEGIN
  INSERT INTO identity_members(id,status,created_at) VALUES(u,'ACTIVE',now());
  INSERT INTO map_rooms(id,created_by,room_kind,created_at) VALUES(room,u,'PLANNER',now());
  INSERT INTO trip_plans(id,room_id,title,start_date,end_date) VALUES(plan,room,'stamp QA',current_date,current_date);
  INSERT INTO trip_days(id,plan_id,service_date) VALUES(day_id,plan,current_date);
  INSERT INTO trip_custom_places(id,plan_id,name,kind) VALUES(cp,plan,'stamp QA','HANOK');
  BEGIN
    INSERT INTO trip_exports(id,owner_id,source_plan_id,current_version) VALUES(ex,u,plan,1);
    INSERT INTO trip_export_versions(export_id,version,source_revision,schema_version,snapshot,created_at)
      VALUES(ex,1,1,1,'{}',now());
    IF EXISTS (SELECT FROM stamp_activity_days WHERE member_id=u)
       THEN RAISE EXCEPTION 'empty plan credited'; END IF;
    RAISE SQLSTATE 'Z1009';
  EXCEPTION WHEN SQLSTATE 'Z1009' THEN NULL;
  END;
  INSERT INTO trip_stops(id,plan_id,day_id,position,custom_place_id,stay_min)
    VALUES(gen_random_uuid(),plan,day_id,1,cp,30);
  INSERT INTO trip_exports(id,owner_id,source_plan_id,current_version) VALUES(ex,u,plan,1);
  INSERT INTO trip_export_versions(export_id,version,source_revision,schema_version,snapshot,created_at)
    VALUES(ex,1,1,1,'{}',now()-interval '2 days'),(ex,2,2,1,'{}',now()-interval '1 day');
  IF (SELECT count(*) FROM stamp_activity_days WHERE member_id=u AND source='PLAN_CREATE')<>1
     THEN RAISE EXCEPTION 'first export credit'; END IF;
  BEGIN
    INSERT INTO stamp_reward_claims(member_id,code) VALUES(u,'smile_profile');
    INSERT INTO stamp_reward_equipment(member_id,slot,code) VALUES(u,'COVER','smile_profile');
    RAISE EXCEPTION 'invalid slot allowed';
  EXCEPTION WHEN foreign_key_violation THEN NULL;
  END;
  IF EXISTS (SELECT FROM stamp_reward_claims WHERE member_id=u)
     THEN RAISE EXCEPTION 'claim survived failed equipment write'; END IF;
  INSERT INTO diary_months(owner_id,month_kst) VALUES(u,month_start);
  INSERT INTO diary_jobs(id,owner_id,month_kst,op_id,request_fingerprint,export_id,version,state,expires_at)
    VALUES(job,u,month_start,gen_random_uuid(),'test',ex,1,'RUNNING',now()+interval '1 hour');
  IF EXISTS (SELECT FROM stamp_activity_days WHERE member_id=u AND source='DIARY_CREATE')
     THEN RAISE EXCEPTION 'running job credited'; END IF;
  UPDATE diary_jobs SET state='SUCCEEDED',result='[1,2,3,4]' WHERE id=job;
  IF (SELECT count(*) FROM stamp_activity_days WHERE member_id=u AND source='DIARY_CREATE')<>1
     THEN RAISE EXCEPTION 'first diary credit'; END IF;
  DELETE FROM trip_exports WHERE id=ex;
  IF (SELECT count(*) FROM stamp_activity_days WHERE member_id=u)<>2
     THEN RAISE EXCEPTION 'source removal lost credited days'; END IF;
END $$;
ROLLBACK;
