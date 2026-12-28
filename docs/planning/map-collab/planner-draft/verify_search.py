"""Compare full ordered ID sets in a disposable planner lab. No raw places logged."""
def verify(db):
    print("GIN bytes", db.execute("SELECT pg_relation_size('onmaru.planner_catalog_bigrams')").fetchone()[0], flush=True)
    for term in ("비빔밥","한옥마을","없는장소xyz","전주","가가가","서울역","카페","호텔"):
        sql = """SELECT public_id FROM onmaru.planner_catalog WHERE active AND strpos(terms,%s)>0 """
        order = " ORDER BY (category='HANOK') DESC,name,public_id"
        indexed = sql+" AND onmaru.planner_bigrams(terms) @> onmaru.planner_bigrams(%s)"
        before = db.execute(sql+order,(term,)).fetchall()
        after = db.execute(indexed+order,(term,term)).fetchall()
        if before != after:
            raise ValueError("ordered ID mismatch "+term)
        print("MATCH",term,len(after),flush=True)
        for label,query,args in (("original",sql,(term,)),("indexed",indexed,(term,term))):
            plan=db.execute("EXPLAIN (ANALYZE,BUFFERS,FORMAT JSON) "+query+order+" LIMIT 11",args).fetchone()[0][0]
            node=plan["Plan"]
            print(label,term,plan["Execution Time"],node["Shared Hit Blocks"]+node["Shared Read Blocks"],
                  "gin" if "planner_catalog_bigrams" in str(plan) else "other", flush=True)
