package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.text.Normalizer;
import java.sql.SQLException;
import java.util.*;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

final class PlannerSearch {
    static final Set<String> CATEGORIES=Set.of("ALL","FOOD","HANOK","CAFE","STAY");

    static final Set<Integer> MAP_RADII = Set.of(300, 500, 1000, 3000, 5000);

    static ObjectNode catalog(PlanDb q, JsonNode body) throws SQLException {
        return catalog(q, body, Set.of(300, 500, 1000));
    }

    static ObjectNode catalog(PlanDb q, JsonNode body, Set<Integer> allowedRadii) throws SQLException {
        String category=body.path("category").asText("ALL");
        int page=body.path("page").asInt();
        String term=Normalizer.normalize(body.path("query").asText("").strip(),Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
        check(CATEGORIES.contains(category)&&page>=1&&page<=3&&term.length()<=80,400,"INVALID_QUERY");
        var scope=body.path("scope");
        String type=scope.path("type").asText();
        var args=new ArrayList<Object>();
        var conditions=new StringBuilder("active");
        String distance="NULL::float8";
        String coverage="PARTIAL";
        switch(type){
            case "NEARBY" -> {
                double lat=scope.path("lat").asDouble(Double.NaN),lng=scope.path("lng").asDouble(Double.NaN);
                int radius=scope.path("radiusM").asInt();
                check(Math.abs(lat)<=90&&Math.abs(lng)<=180&&allowedRadii.contains(radius),400,"INVALID_QUERY");
                distance="""
                    12742000*asin(sqrt(least(1,power(sin(radians(lat-?)/2),2)+
                    cos(radians(lat))*cos(radians(?))*power(sin(radians(lng-?)/2),2))))
                    """;
                conditions.append(" AND lat BETWEEN ? AND ? AND lng BETWEEN ? AND ?");
                args.addAll(List.of(lat,lat,lng,lat-radius/110000.,lat+radius/110000.,lng-radius/85000.,lng+radius/85000.));
            }
            case "REGION" -> {
                String region=scope.path("regionCode").asText();
                check(!region.isBlank() && region.length()<=32,400,"INVALID_QUERY");
                conditions.append(" AND region_code=?");
                args.add(region);
                int types=q.first("SELECT to_json(count(distinct category)) FROM planner_catalog WHERE active AND region_code=? AND (?='ALL' OR category=?)",region,category,category).asInt();
                coverage=types==0?"UNSUPPORTED":types==(category.equals("ALL")?4:1)?"FULL":"PARTIAL";
            }
            default -> check(scope.isMissingNode()&&!term.isBlank(),400,"INVALID_QUERY");
        }
        if(!category.equals("ALL")){conditions.append(" AND category=?");args.add(category);}
        // An ordered prefix is definitive only when it fills this page plus the lookahead.
        // Otherwise run the full exact search, without mixing snapshots or concatenating rows.
        if(scope.isMissingNode() && term.codePointCount(0,term.length())==2){
            var probeArgs=new ArrayList<>(args);
            probeArgs.add(term);
            probeArgs.add((page-1)*10);
            var first=q.rows(PROJECTION+"""
                NULL::float8 AS meters FROM (
                    SELECT * FROM planner_catalog WHERE active
                    ORDER BY CASE WHEN category='HANOK' THEN 0 ELSE 1 END,name,public_id LIMIT 2048
                ) ranked WHERE
                """+conditions+" AND strpos(terms,?)>0) candidates"+ORDER,probeArgs.toArray());
            if(first.size()==11)return page(first,page,coverage);
        }
        // Match the active GIN expression. Keep exact substring verification for repeated or reordered pairs.
        if(term.codePointCount(0,term.length())>=2 && !type.equals("NEARBY")){
            conditions.append(" AND onmaru.planner_bigrams(terms) @> onmaru.planner_bigrams(?)");
            args.add(term);
        }
        if(!term.isBlank()){conditions.append(" AND strpos(terms,?)>0");args.add(term);}
        String nearby="";
        if(type.equals("NEARBY")){nearby=" WHERE meters<=?";args.add(scope.get("radiusM").asInt());}
        args.add((page-1)*10);
        var items=q.rows(PROJECTION+distance+" AS meters FROM planner_catalog WHERE "+conditions+
            ") candidates"+nearby+ORDER,args.toArray());
        return page(items,page,coverage);
    }

    private static final String PROJECTION="""
            SELECT json_build_object('placeId',public_id,'catalogRevisionId',revision_id,'provider',provider,
              'category',category,'dataAsOf',data_as_of,'name',name,'address',address,'regionCode',region_code,
              'lat',lat,'lng',lng,'distanceM',round(meters)::int)
            FROM (SELECT *,
            """;
    private static final String ORDER=" ORDER BY meters, (category='HANOK') DESC,name,public_id LIMIT 11 OFFSET ?";

    private static ObjectNode page(ArrayNode items,int page,String coverage){
        boolean more=items.size()>10;
        if(more) items.remove(10);
        var result=JSON.createObjectNode().put("source","ONMARU").put("coverage",coverage).put("hasMore",page<3&&more);
        result.set("items",items);
        return result;
    }
}
