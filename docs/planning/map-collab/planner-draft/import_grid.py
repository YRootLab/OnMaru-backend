"""Atomically publish a reviewed, complete national index into a planner database."""
import sqlite3
from pathlib import Path
import uuid
import sys
import psycopg

def publish(db, file):
    with sqlite3.connect(Path(file).resolve().as_uri()+'?mode=ro',uri=True) as src,db.transaction():
        count=src.execute('select count(*) from places').fetchone()[0]
        if count<800000 or any(src.execute('select sum(total) from overview where level=?',(i,)).fetchone()[0]!=count for i in (3,4)):
            raise ValueError('expected a full national release')
        db.execute("SELECT pg_advisory_xact_lock(1008074)")
        db.execute('CREATE TEMP TABLE stage (LIKE onmaru.planner_catalog) ON COMMIT DROP')
        release=uuid.uuid4()
        with db.cursor().copy('COPY stage FROM STDIN') as copy:
            for r in src.execute("SELECT placeId,provider,category,dataAsOf,name,coalesce(address,''),regionCode,lat,lng,terms FROM places"):
                copy.write_row((r[0],release,*r[1:],True))
        db.execute('ALTER TABLE stage ADD PRIMARY KEY(public_id)')
        db.execute('UPDATE onmaru.planner_catalog SET active=false WHERE active AND NOT EXISTS (SELECT FROM stage WHERE stage.public_id=planner_catalog.public_id)')
        db.execute("""INSERT INTO onmaru.planner_catalog SELECT * FROM stage ON CONFLICT(public_id) DO UPDATE SET
            (revision_id,provider,category,data_as_of,name,address,region_code,lat,lng,terms,active)=
            (excluded.revision_id,excluded.provider,excluded.category,excluded.data_as_of,excluded.name,
             excluded.address,excluded.region_code,excluded.lat,excluded.lng,excluded.terms,true)""")
        db.execute('DELETE FROM onmaru.planner_grid')
        with db.cursor().copy('COPY onmaru.planner_grid FROM STDIN') as copy:
            for r in src.execute('SELECT level,category,id,lat,lng,total FROM overview'):
                copy.write_row(r)
        db.execute('ANALYZE onmaru.planner_catalog')
        print('published',release,count)

if __name__=='__main__':
    import os
    with psycopg.connect(os.environ['PLANNER_IMPORT_DSN']) as db:
        publish(db,sys.argv[1])
