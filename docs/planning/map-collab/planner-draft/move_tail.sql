-- 현재 플랜 잠금과 회원 확인은 호출 트랜잭션에서 수행한다. 마지막 방문을 다른 날 끝으로 이동한다.
CREATE FUNCTION onmaru.move_tail(p uuid, a uuid, b uuid, s uuid, actor uuid, op uuid,
    av bigint, bv bigint, sv bigint, minutes integer) RETURNS bigint
LANGUAGE plpgsql SET search_path=onmaru,pg_catalog AS $$
DECLARE
    old_event trip_events%ROWTYPE;
    fingerprint bytea := convert_to(jsonb_build_array(a,b,s,av,bv,sv,minutes)::text,'UTF8');
    dest trip_stops%ROWTYPE;
    v bigint;
BEGIN
    PERFORM 1 FROM trip_plans t JOIN map_room_members m ON m.room_id=t.room_id
        WHERE t.id=p AND m.member_id=actor FOR UPDATE OF t,m;
    IF NOT FOUND THEN RAISE EXCEPTION 'NOT_MEMBER'; END IF;
    SELECT * INTO old_event FROM trip_events WHERE plan_id=p AND op_id=op;
    IF FOUND THEN
        IF old_event.actor_id IS DISTINCT FROM actor OR old_event.request_fingerprint<>fingerprint
            THEN RAISE EXCEPTION 'OP_MISMATCH'; END IF;
        RETURN old_event.revision;
    END IF;
    IF a=b OR minutes IS NULL OR minutes NOT BETWEEN 0 AND 1440 THEN RAISE EXCEPTION 'INVALID_MOVE'; END IF;
    IF NOT EXISTS(SELECT FROM trip_days WHERE plan_id=p AND id=a AND day_version=av)
        OR NOT EXISTS(SELECT FROM trip_days WHERE plan_id=p AND id=b AND day_version=bv)
        THEN RAISE EXCEPTION 'DAY_CONFLICT'; END IF;
    IF EXISTS(SELECT FROM trip_leases WHERE stop_id=s AND expires_at>now()) THEN RAISE EXCEPTION 'LEASED'; END IF;
    PERFORM 1 FROM trip_stops WHERE day_id=a AND id=s AND stop_version=sv
        AND position=(SELECT max(position) FROM trip_stops WHERE day_id=a);
    IF NOT FOUND THEN RAISE EXCEPTION 'STOP_CONFLICT'; END IF;
    SELECT * INTO dest FROM trip_stops WHERE day_id=b ORDER BY position DESC LIMIT 1;
    IF dest.id IS NOT NULL AND (dest.fixed_start_min IS NULL OR dest.fixed_start_min+dest.stay_min+minutes+
        (SELECT stay_min FROM trip_stops WHERE id=s)>1440) THEN RAISE EXCEPTION 'REVIEW_TIME'; END IF;
    DELETE FROM trip_legs WHERE day_id=a AND to_stop_id=s;
    UPDATE trip_stops SET day_id=b, position=coalesce(dest.position,0)+1,
        stop_version=stop_version+1, fixed_start_min=NULL WHERE id=s;
    IF dest.id IS NOT NULL THEN INSERT INTO trip_legs VALUES (b,dest.id,s,'WALK',minutes); END IF;
    UPDATE trip_days SET day_version=day_version+1 WHERE id IN (a,b);
    UPDATE trip_plans SET revision=revision+1, updated_at=now() WHERE id=p RETURNING revision INTO v;
    INSERT INTO trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
        VALUES(p,v,op,actor,'edit',fingerprint,jsonb_build_object('opId',op,'planId',p,'planRevision',v,
        'changedDayIds',ARRAY[a,b],'createdStops','[]'::jsonb),ARRAY[a,b],false);
    RETURN v;
END $$;
