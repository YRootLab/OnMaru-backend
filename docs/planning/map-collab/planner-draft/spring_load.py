"""Run real Spring HTTP on a private, disposable PostgreSQL instance with fixture identities."""
from pathlib import Path
import tempfile, subprocess, sys, secrets, socket, os
import psycopg

pg=Path(sys.argv[1]).resolve()
root=Path(__file__).resolve().parents[4]
baseline=root/'apps/spring-api/src/main/resources/db/migration/baseline'
with tempfile.TemporaryDirectory(dir='/tmp') as tmp:
    key=secrets.token_hex(24)
    path=Path(tmp)
    (path/'pw').write_text(key)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0))
        port=sock.getsockname()[1]
    subprocess.run([pg/'initdb','-D',path/'data','-U','planner','--pwfile',path/'pw','-A','scram-sha-256','--no-locale','-E','UTF8'],check=True,stdout=subprocess.DEVNULL)
    ctl=[pg/'pg_ctl','-D',path/'data','-w']
    subprocess.run(ctl+['-l',path/'log','-o',f'-k {tmp} -h 127.0.0.1 -p {port}','start'],check=True)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0))
        redis_port=sock.getsockname()[1]
    redis=subprocess.Popen([Path(sys.executable).parent/'redis-server','--bind','127.0.0.1','--port',str(redis_port),'--dir',tmp,'--save',''],stdout=subprocess.DEVNULL)
    try:
        with psycopg.connect(host='127.0.0.1',port=port,user='planner',password=key,dbname='postgres') as db:
            db.execute("""CREATE SCHEMA onmaru;
                CREATE SCHEMA onmaru_registry;
                CREATE TABLE onmaru_registry.migration_version_reservations(version text PRIMARY KEY,reserved_for text NOT NULL,issue_number integer NOT NULL,description text NOT NULL);
                SET search_path=onmaru,pg_catalog;
                CREATE TABLE identity_members(id uuid PRIMARY KEY,status text,created_at timestamptz);
                CREATE TABLE catalog_place_public_ids(public_id varchar PRIMARY KEY);
                CREATE TABLE catalog_regions(id uuid PRIMARY KEY);
                CREATE TABLE catalog_dataset_revisions(id uuid PRIMARY KEY);
                CREATE TABLE catalog_place_versions(revision_id uuid,place_id uuid, PRIMARY KEY(revision_id,place_id));""")
            for v in ['058','074']:
                db.execute(next(baseline.glob('V'+v+'*.sql')).read_text())
            if len(sys.argv)>2:
                from import_grid import publish
                publish(db,sys.argv[2])
        subprocess.run(['./gradlew',':apps:spring-api:test','--tests','*PlannerHttpTests','--rerun'],cwd=root,check=True,
            env=dict(os.environ,PLANNER_TEST_PORT=str(port),PLANNER_TEST_KEY=key,PLANNER_FULL=str(len(sys.argv)>2),ONMARU_PLANNER_REDISURL=f"redis://127.0.0.1:{redis_port}"))
    finally:
        redis.terminate()
        redis.wait(timeout=5)
        subprocess.run(ctl+['stop','-m','fast'],check=True)
