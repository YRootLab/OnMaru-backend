-- model.sql 적용 후 비어 있는 격리 DB에서 psql -v ON_ERROR_STOP=1 로 실행. 커밋하지 않는다.
BEGIN;
SET LOCAL search_path=onmaru,pg_catalog;
DO $$
DECLARE
  u uuid:=gen_random_uuid(); v uuid:=gen_random_uuid(); r uuid:=gen_random_uuid();
  r2 uuid:=gen_random_uuid(); p uuid:=gen_random_uuid(); q uuid:=gen_random_uuid();
  a uuid:=gen_random_uuid(); b uuid:=gen_random_uuid(); c uuid:=gen_random_uuid();
  s uuid:=gen_random_uuid(); t uuid:=gen_random_uuid(); z uuid:=gen_random_uuid();
  place uuid:=gen_random_uuid(); op uuid:=gen_random_uuid(); e uuid:=gen_random_uuid();
BEGIN
  INSERT INTO identity_members(id,status,created_at) VALUES (u,'ACTIVE',now()),(v,'ACTIVE',now());
  INSERT INTO map_rooms(id,created_by,created_at,expires_at) VALUES
    (r,u,now(),now()+interval '72 hours'),(r2,v,now(),now()+interval '72 hours');
  INSERT INTO map_room_members(room_id,member_id,role,joined_at) VALUES (r,u,'OWNER',now()),(r2,v,'OWNER',now());
  BEGIN
    UPDATE map_rooms SET expires_at=NULL WHERE id=r;
    RAISE EXCEPTION 'temporary room without expiry';
  EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN
    INSERT INTO trip_plans(id,room_id,title,start_date,end_date)
      VALUES(p,r,'전주','2027-01-16','2027-01-17');
    RAISE EXCEPTION 'plan in temporary room';
  EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  UPDATE map_rooms SET room_kind='PLANNER',expires_at=NULL WHERE id IN (r,r2);
  BEGIN
    UPDATE map_rooms SET expires_at=now()+interval '72 hours' WHERE id=r;
    RAISE EXCEPTION 'planner with fixed expiry';
  EXCEPTION WHEN check_violation THEN NULL; END;
  INSERT INTO trip_plans(id,room_id,title,start_date,end_date) VALUES
    (p,r,'전주','2027-01-16','2027-01-17'), (q,r2,'서울','2027-01-17','2027-01-17');
  INSERT INTO trip_days(id,plan_id,service_date) VALUES
    (a,p,'2027-01-16'),(b,p,'2027-01-17'),(c,q,'2027-01-17');
  -- 겹치는 날짜로 이동할 때 중간 중복만 허용한다.
  SET CONSTRAINTS trip_service_date_uk DEFERRED;
  UPDATE trip_days SET service_date=service_date+1 WHERE id=a;
  UPDATE trip_days SET service_date=service_date+1 WHERE id=b;
  SET CONSTRAINTS trip_service_date_uk IMMEDIATE;
  BEGIN
    UPDATE trip_days SET service_date='2027-01-17' WHERE id=b;
    RAISE EXCEPTION 'duplicate date accepted';
  EXCEPTION WHEN unique_violation THEN NULL; END;
  UPDATE trip_days SET service_date=service_date-1 WHERE plan_id=p;
  INSERT INTO map_room_invites(id,room_id,token_hash,created_by,created_at,expires_at)
    VALUES(gen_random_uuid(),r,repeat('1',64),u,now(),now()+interval '72 hours');
  -- 72시간 경계의 링크와 90일 뒤의 참여자 접근 조건을 같은 데이터로 비교한다.
  IF EXISTS(SELECT FROM map_room_invites WHERE room_id=r AND expires_at>now()+interval '72 hours')
    OR EXISTS(SELECT FROM map_rooms WHERE id=r AND expires_at<=now()+interval '90 days')
    OR NOT EXISTS(SELECT FROM trip_plans pl JOIN map_rooms mr ON mr.id=pl.room_id
      JOIN map_room_members m ON m.room_id=mr.id
      WHERE pl.id=p AND m.member_id=u AND mr.status='ACTIVE' AND mr.expires_at IS NULL)
    THEN RAISE EXCEPTION 'link expiry leaked into plan'; END IF;
  BEGIN
    INSERT INTO trip_stops(id,plan_id,day_id,position,place_public_id,catalog_name,catalog_lat,catalog_lng,stay_min,catalog_revision_id,catalog_provider,catalog_category,catalog_data_as_of)
      VALUES(gen_random_uuid(),p,a,99,'p-ext-probe','검증용',35,127,30,gen_random_uuid(),'ONMARU','HANOK',current_date);
    RAISE EXCEPTION 'external place accepted';
  EXCEPTION WHEN check_violation THEN
    IF SQLERRM NOT LIKE '%trip_catalog_source_ck%' THEN RAISE; END IF;
  END;
  BEGIN
    INSERT INTO trip_stops(id,plan_id,day_id,position,place_public_id,catalog_name,catalog_lat,catalog_lng,stay_min)
      VALUES(gen_random_uuid(),p,a,99,'p-missing-snapshot','검증용',35,127,30);
    RAISE EXCEPTION 'missing catalog snapshot accepted';
  EXCEPTION WHEN check_violation THEN
    IF SQLERRM NOT LIKE '%trip_snapshot_ck%' THEN RAISE; END IF;
  END;
  INSERT INTO trip_custom_places(id,plan_id,name,kind) VALUES(place,p,'우리 숙소','STAY');
  INSERT INTO trip_stops(id,plan_id,day_id,position,custom_place_id,stay_min) VALUES
    (s,p,a,1,place,40),(t,p,a,2,place,60),(z,p,b,1,place,40);
  SET CONSTRAINTS ALL IMMEDIATE;
  BEGIN
    INSERT INTO trip_stops(id,plan_id,day_id,position,custom_place_id,stay_min)
      VALUES(gen_random_uuid(),q,c,1,place,30);
    RAISE EXCEPTION 'cross plan allowed';
  EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  BEGIN
    INSERT INTO trip_legs VALUES(a,s,z,'WALK',10);
    RAISE EXCEPTION 'cross day leg allowed';
  EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  BEGIN
    UPDATE trip_stops SET position=1 WHERE id=t;
    RAISE EXCEPTION 'duplicate position allowed';
  EXCEPTION WHEN unique_violation THEN NULL; END;
  BEGIN
    UPDATE trip_custom_places SET lat=35.8 WHERE id=place;
    RAISE EXCEPTION 'partial coordinates allowed';
  EXCEPTION WHEN check_violation THEN NULL; END;
  BEGIN
    UPDATE trip_plans SET end_date=start_date+60 WHERE id=p;
    RAISE EXCEPTION 'day 61 allowed';
  EXCEPTION WHEN check_violation THEN NULL; END;
  SET CONSTRAINTS ALL DEFERRED;
  UPDATE trip_stops SET position=3-position WHERE day_id=a;
  INSERT INTO trip_legs VALUES(a,t,s,'WALK',10);
  INSERT INTO trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
    VALUES(p,1,op,u,'create','f','{}',ARRAY[a,b],true);
  BEGIN
    UPDATE trip_stops SET stay_min=70 WHERE id=s;
    INSERT INTO trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
      VALUES(p,2,op,u,'edit','f','{}',ARRAY[a],false);
    RAISE EXCEPTION 'duplicate operation allowed';
  EXCEPTION WHEN unique_violation THEN NULL; END;
  IF (SELECT stay_min FROM trip_stops WHERE id=s)<>40 THEN RAISE EXCEPTION 'partial write'; END IF;
  INSERT INTO trip_exports(id,owner_id,source_plan_id,current_version) VALUES(e,u,p,1);
  INSERT INTO trip_export_versions VALUES(e,1,1,1,'{}',now());
  INSERT INTO trip_export_receipts VALUES(u,op,'f',e,1);
  SET CONSTRAINTS ALL IMMEDIATE;
  BEGIN
    INSERT INTO trip_export_receipts VALUES(v,op,'f',e,1);
    RAISE EXCEPTION 'foreign receipt allowed';
  EXCEPTION WHEN foreign_key_violation THEN NULL; END;
  BEGIN
    INSERT INTO diary_months VALUES(u,'2027-01-01',1,3);
    RAISE EXCEPTION 'over quota';
  EXCEPTION WHEN check_violation THEN NULL; END;
  SET CONSTRAINTS ALL DEFERRED;
  DELETE FROM map_rooms WHERE id=r;
  SET CONSTRAINTS ALL IMMEDIATE;
  IF EXISTS(SELECT FROM trip_stops WHERE plan_id=p) OR NOT EXISTS(SELECT FROM trip_exports WHERE id=e)
    THEN RAISE EXCEPTION 'export isolation'; END IF;
  RAISE NOTICE 'planner relational checks passed';
END $$;
ROLLBACK;
