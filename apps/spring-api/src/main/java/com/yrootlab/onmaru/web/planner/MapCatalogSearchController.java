package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class MapCatalogSearchController {
    private final ObjectProvider<DataSource> sources;

    public MapCatalogSearchController(ObjectProvider<DataSource> sources) {
        this.sources = sources;
    }

    @GetMapping("/api/v1/map/info/search")
    public ResponseEntity<?> search(
            @RequestParam(value="query", defaultValue="") String query,
            @RequestParam(value="category", defaultValue="ALL") String category,
            @RequestParam(value="page", defaultValue="1") int page,
            @RequestParam(value="lat", required=false) Double lat,
            @RequestParam(value="lng", required=false) Double lng,
            @RequestParam(value="radiusM", required=false) Integer radius) {
        try {
            var input = request(query, category, page, lat, lng, radius);
            var source = sources.getIfAvailable();
            if (source != null) {
                try (var db = source.getConnection()) {
                    db.setReadOnly(true);
                    db.setAutoCommit(false);
                    try {
                        var sql = new PlanDb(db);
                        sql.update("SET LOCAL statement_timeout='2s'");
                        var result = PlannerSearch.catalog(sql, input, PlannerSearch.MAP_RADII);
                        result.withArray("items").forEach(item -> ((ObjectNode)item).retain(
                                "placeId","name","address","category","lat","lng","distanceM","provider","dataAsOf"));
                        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                                .body(PlanDb.JSON.convertValue(result, Object.class));
                    } finally {
                        db.rollback();
                    }
                }
            }
        } catch (PlanDb.Failure invalid) {
            return ResponseEntity.badRequest().body(Map.of("code","INVALID_QUERY"));
        } catch (SQLException unavailable) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Map search unavailable, SQLState {}", unavailable.getSQLState());
        }
        return ResponseEntity.status(503).body(Map.of("code","SEARCH_UNAVAILABLE"));
    }

    static ObjectNode request(String query,String category,int page,Double lat,Double lng,Integer radius) {
        PlanDb.check(query.length()<=80 && PlannerSearch.CATEGORIES.contains(category)
                && page>=1 && page<=3,400,"INVALID_QUERY");
        var input = PlanDb.JSON.createObjectNode().put("page",page).put("category",category).put("query",query);
        if (lat!=null || lng!=null || radius!=null) {
            PlanDb.check(lat!=null && lng!=null && Math.abs(lat)<=90 && Math.abs(lng)<=180
                    && radius!=null && PlannerSearch.MAP_RADII.contains(radius),400,"INVALID_QUERY");
            input.putObject("scope").put("type","NEARBY").put("lat",lat).put("lng",lng).put("radiusM",radius);
        } else {
            var term = Normalizer.normalize(query,Normalizer.Form.NFKC);
            PlanDb.check(term.codePoints().filter(Character::isLetterOrDigit).count()>=2,400,"INVALID_QUERY");
        }
        return input;
    }
}
