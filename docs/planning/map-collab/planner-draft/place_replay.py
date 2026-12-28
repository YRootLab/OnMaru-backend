"""새 일회용 PostgreSQL 클러스터에서만 실행한다. 인자 하나는 PostgreSQL bin 경로다."""
from collections import Counter
from time import perf_counter
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Barrier
from uuid import uuid4

import psycopg

here = Path(__file__).resolve().parent
baseline = here.parents[3] / "apps/spring-api/src/main/resources/db/migration/baseline"


def replay(connect):
    # 장소 데이터는 축약한 PK/좌표 표본만 사용한다. 공간 계산과 API 인가는 검증 대상에서 제외한다.
    with connect() as db:
        run = db.execute
        run("""CREATE SCHEMA onmaru;
            SET search_path=onmaru,pg_catalog;
            CREATE TABLE identity_members(id uuid PRIMARY KEY,status text,created_at timestamptz);
            CREATE TABLE catalog_place_public_ids(public_id varchar PRIMARY KEY);
            CREATE TABLE catalog_regions(id uuid PRIMARY KEY);
            CREATE TABLE catalog_dataset_revisions(id uuid PRIMARY KEY);
            CREATE TABLE catalog_place_versions(revision_id uuid,place_id uuid, PRIMARY KEY(revision_id,place_id));""")
        run(next(baseline.glob("V058*.sql")).read_text().split("INSERT INTO onmaru_registry")[0])
        for name in ("model.sql", "place_search.sql", "check.sql"):
            run((here / name).read_text())
        rev, area, place, user, peer, room, plan = (uuid4() for _ in range(7))
        run("INSERT INTO catalog_regions VALUES (%s)", (area,))
        run("INSERT INTO catalog_dataset_revisions VALUES (%s)", (rev,))
        run("INSERT INTO catalog_place_versions VALUES (%s,%s)", (rev, place))
        run("INSERT INTO planner_region_coverage VALUES (%s,%s,'FOOD','2026-09-30')", (rev,area))
        for key, category in [(uuid4(),'FOOD'),(place,'CAFE'),(place,'FOOD')]:
            try:
                run("INSERT INTO planner_place_search VALUES (%s,%s,%s,%s,'한국집')", (rev,key,area,category))
            except psycopg.errors.ForeignKeyViolation:
                assert key != place or category == 'CAFE'
            else:
                assert key == place and category == 'FOOD'
        run("INSERT INTO catalog_place_public_ids VALUES ('p-test-food')")
        run("INSERT INTO identity_members(id) VALUES (%s),(%s)", (user,peer))
        run("""INSERT INTO map_rooms(id,created_by,created_at,room_kind)
               VALUES (%s,%s,now(),'PLANNER')""", (room,user))
        run("""INSERT INTO map_room_members VALUES (%s,%s,'OWNER',now()),(%s,%s,'MEMBER',now())""",
            (room,user,room,peer))
        run("""INSERT INTO trip_plans(id,room_id,title,start_date,end_date)
               VALUES (%s,%s,'전주','2027-01-16','2027-01-17')""", (plan,room))
        for day_no, count, start in [(1,3,790),(2,2,660)]:
            day, op, other = uuid4(), uuid4(), uuid4()
            run("INSERT INTO trip_days(id,plan_id,service_date) VALUES (%s,%s,%s)",
                (day,plan,f"2027-01-{15+day_no}"))
            for pos in range(1,count+1):
                prev=uuid4()
                run("""INSERT INTO trip_stops(id,plan_id,day_id,position,place_public_id,catalog_name,
                    catalog_revision_id,catalog_provider,catalog_category,catalog_data_as_of,catalog_lat,catalog_lng,stay_min) VALUES (%s,%s,%s,%s,'p-test-food','앞 방문',%s,'SEMAS','FOOD','2026-09-30',35,127,30)""",
                    (prev,plan,day,pos,rev))

            waits=[]
            def write(key, fingerprint=b"same-request"):
                with connect() as c, c.transaction():
                    q=c.execute
                    q("SET LOCAL search_path=onmaru,pg_catalog")
                    wait.wait(timeout=8)
                    tick=perf_counter()
                    q("SELECT revision FROM trip_plans WHERE id=%s FOR UPDATE",(plan,))
                    waits.append((perf_counter()-tick)*1000)
                    receipt = q("SELECT actor_id, request_fingerprint FROM trip_events WHERE plan_id=%s AND op_id=%s",
                                (plan, key)).fetchone()
                    if receipt:
                        return "replay" if receipt == (user, fingerprint) else "mismatch"
                    if not q("""UPDATE trip_days SET day_version=day_version+1
                                WHERE id=%s AND day_version=1 RETURNING id""",(day,)).fetchone():
                        return 'conflict'
                    new=uuid4()
                    q("""INSERT INTO trip_stops(id,plan_id,day_id,position,place_public_id,catalog_name,
                       catalog_revision_id,catalog_provider,catalog_category,catalog_data_as_of,catalog_lat,catalog_lng,stay_min,fixed_start_min)
                       VALUES (%s,%s,%s,%s,'p-test-food','한국집',%s,'SEMAS','FOOD','2026-09-30',35.81,127.15,60,%s)""",
                      (new,plan,day,count+1,rev,start))
                    q("INSERT INTO trip_legs VALUES (%s,%s,%s,'WALK',NULL)",(day,prev,new))
                    v=q("UPDATE trip_plans SET revision=revision+1 WHERE id=%s RETURNING revision",
                        (plan,)).fetchone()[0]
                    q("""INSERT INTO trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,
                       receipt,changed_day_ids,meta_changed) VALUES (%s,%s,%s,%s,'edit',%s,
                       jsonb_build_object('stopId',%s::uuid),%s,false)""",
                      (plan,v,key,user,fingerprint,new,[day]))
                    return 'created'

            wait = Barrier(16)
            with ThreadPoolExecutor(16) as pool:
                assert Counter(pool.map(write, [op]*16)) == {"created": 1, "replay": 15}
                wait = Barrier(1)
                assert write(op, b"changed") == "mismatch"

                def timed(key):
                    start_time = perf_counter()
                    return write(key), (perf_counter()-start_time)*1000

                waits.clear()
                results = list(pool.map(timed, [op, other]*80))
                assert Counter(status for status, _ in results) == {"replay": 80, "conflict": 80}
                print("SELECT FOR UPDATE incl roundtrip p95 ms",sorted(waits)[151])
                times = sorted(ms for _, ms in results)
                print(f"day {day_no} connections included n=160 p50={times[79]:.2f} p95={times[151]:.2f} ms")
            with connect() as reader:
                reader.execute("SET search_path=onmaru,pg_catalog")
                rows=reader.execute("""SELECT s.position,s.fixed_start_min+s.stay_min,l.travel_min,
                    s.id::text=e.receipt->>'stopId',s.catalog_lat IS NOT NULL AND s.catalog_lng IS NOT NULL
                    FROM trip_stops s JOIN trip_legs l ON l.to_stop_id=s.id
                    JOIN trip_plans p ON p.id=s.plan_id JOIN map_room_members m ON m.room_id=p.room_id
                    JOIN trip_events e ON e.plan_id=p.id AND s.day_id=ANY(e.changed_day_ids)
                    WHERE s.catalog_provider='SEMAS' AND s.catalog_category='FOOD' AND s.catalog_revision_id=%s
                    AND s.catalog_data_as_of='2026-09-30' AND s.day_id=%s AND m.member_id=%s AND s.catalog_name='한국집'""",(rev,day,peer)).fetchall()
                assert rows==[(count+1,start+60,None,True,True)],rows
                print('day',day_no,'peer read',rows,'retry and version conflict OK')
        assert run("SELECT count(*) FROM trip_events WHERE published_at IS NULL").fetchone()==(2,)
        assert run("SELECT count(*) FROM map_room_pins").fetchone()==(0,)

        sql_dir = here.parents[3] / "adapters/persistence-jdbc/src/main/resources/planner"
        claim = (sql_dir / "claim_outbox.sql").read_text()
        ack = (sql_dir / "ack_outbox.sql").read_text().replace("?", "%s")
        def worker(_):
            with connect() as worker_db:
                return worker_db.execute(claim).fetchone()
        with ThreadPoolExecutor(8) as pool:
            leases = [row for row in pool.map(worker, range(8)) if row]
        assert len(leases) == 1 and leases[0][:3] == (plan, 2, 1)
        # 발행 뒤 ACK 유실을 모사한다. 다음 revision은 선두가 성공할 때까지 차단한다.
        run("UPDATE trip_events SET next_attempt_at=now() WHERE plan_id=%s AND revision=2", (plan,))
        retry = run(claim).fetchone()
        assert retry[:3] == (plan, 2, 2)
        assert run(ack, leases[0][:3]).fetchone() is None
        assert not run(claim).fetchone()
        assert run(ack, retry[:3]).fetchone() == (2,)
        last = run(claim).fetchone()
        assert last[:3] == (plan, 3, 1)
        assert run(ack, last[:3]).fetchone() == (3,)
        assert run("SELECT count(*) FROM trip_events WHERE published_at IS NULL").fetchone() == (0,)
        print("outbox: 8 workers, retry, stale ack, ordered drain OK")

        # Sample an actual blocked backend, not statement wall time.
        import time
        with connect() as waiter, ThreadPoolExecutor(1) as pool:
            samples=[]
            lock="SELECT revision FROM onmaru.trip_plans WHERE id=%s FOR UPDATE"
            for _ in range(20):
                with db.transaction():
                    run(lock,(plan,))
                    future=pool.submit(waiter.execute,lock,(plan,))
                    deadline=time.monotonic()+2
                    while True:
                        row=run("""SELECT extract(epoch FROM clock_timestamp()-waitstart)*1000
                            FROM pg_locks WHERE pid=%s AND NOT granted AND waitstart IS NOT NULL""",
                            (waiter.info.backend_pid,)).fetchone()
                        if row:
                            break
                        if time.monotonic()>deadline:
                            raise RuntimeError("no blocked backend")
                    time.sleep(.025)
                    samples.append(float(run("""SELECT extract(epoch FROM clock_timestamp()-waitstart)*1000
                        FROM pg_locks WHERE pid=%s AND NOT granted""",(waiter.info.backend_pid,)).fetchone()[0]))
                future.result(timeout=2)
            print("pg_locks observed blocked ms n=20 injected 25ms p50 p95",sorted(samples)[9],sorted(samples)[18])
        run((here/'move_tail.sql').read_text())
        a,b=[r[0] for r in run("SELECT id FROM trip_days WHERE plan_id=%s ORDER BY service_date",(plan,))]
        sid=run("SELECT id FROM trip_stops WHERE day_id=%s ORDER BY position DESC LIMIT 1",(a,)).fetchone()[0]
        args=(plan,a,b,sid,user,uuid4(),2,2,1,10)
        sql="SELECT move_tail(%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)"
        with db.transaction():
            assert run(sql,args).fetchone()==(4,)
            raise psycopg.Rollback()
        assert run("SELECT revision FROM trip_plans WHERE id=%s",(plan,)).fetchone()==(3,)
        for _ in range(2):
            assert run(sql,args).fetchone()==(4,)
        assert run("SELECT day_id,position,stop_version FROM trip_stops WHERE id=%s",(sid,)).fetchone()==(b,4,2)
        assert run("SELECT count(*) FROM trip_events WHERE published_at IS NULL").fetchone()==(1,)
        print("move tail rollback, replay and outbox OK")


if __name__ == '__main__':
    if not __debug__:
        raise RuntimeError("assert 검증을 활성화하세요")
    pg = Path(sys.argv[1]).resolve()
    with TemporaryDirectory(dir='/tmp') as tmp:
        folder = Path(tmp)/'pg'
        subprocess.run([pg/'initdb','-D',folder,'-U','planner','-A','trust','--no-locale','-E','UTF8'],
                       check=True,stdout=subprocess.DEVNULL)
        ctl=[pg/'pg_ctl','-D',folder,'-w']
        subprocess.run(ctl+['-l',Path(tmp)/'log','-o',f"-k {tmp} -c listen_addresses=''","start"],check=True)
        try:
            replay(lambda: psycopg.connect(host=tmp,dbname='postgres',user='planner',autocommit=True))
        finally:
            subprocess.run(ctl+['stop','-m','fast'],check=True)
