"""Build an immutable H3 overview alongside the national catalog. Run against a fresh copy."""
import sqlite3
import sys
import h3

with sqlite3.connect(sys.argv[1]) as db:
    db.create_function("cell", 3, h3.latlng_to_cell, deterministic=True)
    db.create_function("cy", 1, lambda key: h3.cell_to_latlng(key)[0])
    db.create_function("cx", 1, lambda key: h3.cell_to_latlng(key)[1])
    db.execute("BEGIN")
    db.execute("""CREATE TABLE overview(level INTEGER, category TEXT, id TEXT, lat REAL, lng REAL,
        total INTEGER, PRIMARY KEY(level,category,id))""")
    for level in (3, 4):
        db.execute("""INSERT INTO overview
            SELECT ?,category,key,cy(key),cx(key),count(*) FROM
            (SELECT category,cell(lat,lng,?) AS key FROM places) GROUP BY category,key""",(level,level))
        assert db.execute("SELECT sum(total) FROM overview WHERE level=?", (level,)).fetchone() == db.execute("SELECT count(*) FROM places").fetchone()
    db.execute("CREATE VIRTUAL TABLE nearby_idx USING rtree(id,minlat,maxlat,minlng,maxlng)")
    db.execute("INSERT INTO nearby_idx SELECT rowid,lat,lat,lng,lng FROM places")
    print(db.execute("SELECT level,count(distinct id),sum(total) FROM overview GROUP BY level").fetchall())
