"""Private Docker PostGIS + Redis integration run. No existing databases used."""
import csv, os, pathlib, secrets, subprocess, sys, threading, time
import psycopg
import socket, urllib.request
ai=None
from import_grid import publish

root = pathlib.Path(__file__).resolve().parents[4]
containers = []
stop = threading.Event()
def docker(*args):
    return subprocess.check_output(["docker", *args], text=True).strip()

def launch(port, *args):
    cid = docker("run", "-d", "--rm", "-p", f"127.0.0.1::{port}", *args)
    containers.append(cid)
    return docker("port", cid, str(port)).split(":")[-1]

def monitor():
    file = root / ("out/planner-failover/samples.csv" if os.getenv("PLANNER_FORK_TEST")=="1" else "out/planner-lab/samples.csv")
    file.parent.mkdir(exist_ok=True)
    with file.open("w") as stream, psycopg.connect(**config, autocommit=True) as db:
        writer = csv.writer(stream)
        writer.writerow(["unix","active","waiting","pending","oldest_ms","published"])
        while not stop.wait(.05):
            values = db.execute("""SELECT
              (SELECT count(*) FROM pg_stat_activity WHERE state='active' AND pid<>pg_backend_pid()),
              (SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock'),
              count(*) FILTER(WHERE published_at IS NULL),
              coalesce(extract(epoch from now()-min(created_at) FILTER(WHERE published_at IS NULL))*1000,0),
              count(published_at) FROM onmaru.trip_events""").fetchone()
            row=[time.time(), *values]
            writer.writerow(row)
            temp=file.with_name("current.tmp")
            temp.write_text(",".join(map(str,row))+"\n")
            temp.replace(file.with_name("current.csv"))
            stream.flush()

try:
    key = secrets.token_hex(20)
    port = launch(5432, "-e", "POSTGRES_USER=planner", "-e", "POSTGRES_DB=postgres",
                  "-e", "POSTGRES_PASSWORD="+key,"postgis/postgis:17-3.5-alpine")
    redis = launch(6379, "redis:7-alpine")
    config = dict(host="127.0.0.1",port=port,user="planner",password=key,dbname="postgres")
    for i in range(90):
        try:
            with psycopg.connect(**config): break
        except psycopg.OperationalError: time.sleep(1)
    with psycopg.connect(**config,autocommit=True) as db:
        for path in sorted((root/"apps/spring-api/src/main/resources/db/migration/baseline").glob("V*.sql")):
            print(path.name,flush=True)
            with db.transaction(): db.execute(path.read_text())
        db.execute((root/"docs/api/stamp/check-planner.sql").read_text())
        print("V080 planner + stamp transactional assertions OK",flush=True)
        if len(sys.argv)>1: publish(db,sys.argv[1])
        if len(sys.argv)>1 and os.getenv("PLANNER_VERIFY_SEARCH")=="1":
            from verify_search import verify
            verify(db)
            from hot_search import benchmark
            benchmark(db)
    if len(sys.argv)>1:
        with socket.socket() as sock:
            sock.bind(("127.0.0.1",0))
            ai_port=sock.getsockname()[1]
        os.environ.update(AI_TEST_PORT=str(ai_port),ONMARU_AI_BASE_URL=f"http://127.0.0.1:{ai_port}")
        engine=pathlib.Path(os.environ.get("PLANNER_AI_REPO",root/"ai")).resolve()
        ai=subprocess.Popen([engine/".venv/bin/python",engine/"tests/planner_transport_fixture.py"],cwd=engine)
        for _ in range(100):
            try:
                with urllib.request.urlopen(os.environ["ONMARU_AI_BASE_URL"]+"/health",timeout=1):break
            except OSError:time.sleep(.2)
        else:raise RuntimeError("AI unavailable")
    watcher=threading.Thread(target=monitor,daemon=True)
    watcher.start()
    fork = os.getenv("PLANNER_FORK_TEST") == "1"
    tasks = [":apps:spring-api:plannerFailoverLab"] if fork else [
        ":apps:spring-api:test","--tests","*PlannerHttpTests","--rerun"]
    subprocess.run(["./gradlew",*tasks],cwd=root,
        env=dict(os.environ, PLANNER_TEST_PORT=port, PLANNER_TEST_KEY=key, PLANNER_FULL=str(len(sys.argv)>1),
                 ONMARU_PLANNER_REDISURL=f"redis://127.0.0.1:{redis}", PLANNER_DOCKER_REDIS=containers[1]),check=True)
    stop.set()
    watcher.join()
finally:
    stop.set()
    if ai is not None:
        ai.terminate()
        ai.wait(timeout=10)
    for cid in containers: subprocess.run(["docker","rm","-fv",cid],check=False)
