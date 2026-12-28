"""Paired PostgreSQL probe vs V078. Invoke on the isolated national release only."""
import statistics,time

def benchmark(db):
    base=" FROM onmaru.planner_catalog WHERE active "
    rank=" ORDER BY (category='HANOK') DESC,name,public_id LIMIT 11 OFFSET %s"
    old="SELECT public_id"+base+" AND onmaru.planner_bigrams(terms) @> onmaru.planner_bigrams(%s) AND strpos(terms,%s)>0"+rank
    probe="""SELECT public_id FROM (SELECT * """+base+"""
        ORDER BY CASE WHEN category='HANOK' THEN 0 ELSE 1 END,name,public_id LIMIT 2048
        ) prefix WHERE strpos(terms,%s)>0"""+rank
    print("RANK bytes",db.execute("SELECT pg_relation_size('onmaru.planner_catalog_rank_prefix')").fetchone()[0])
    for term in ('카페','서울','전주','호텔','한옥','가가'):
        def read(fast,offset=0):
            if fast:
                first=db.execute(probe,(term,offset)).fetchall()
                if len(first)==11:return first
            return db.execute(old,(term,term,offset)).fetchall()
        for skip in (0,10,20):
            if read(False,skip)!=read(True,skip):raise ValueError((term,skip))
        times=[[],[]]
        for i in range(20):
            for mode in [i%2,1-i%2]:
                start=time.perf_counter()
                read(mode)
                times[mode].append((time.perf_counter()-start)*1000)
        print("RANK",term,"prefix hits",len(db.execute(probe,(term,0)).fetchall()),
              "old/new p50,p95 ms",[(round(statistics.median(t),2),round(sorted(t)[18],2)) for t in times],flush=True)
