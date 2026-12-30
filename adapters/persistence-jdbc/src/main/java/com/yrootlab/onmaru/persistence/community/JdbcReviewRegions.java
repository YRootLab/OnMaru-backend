package com.yrootlab.onmaru.persistence.community;

import com.yrootlab.onmaru.community.region.RegionLevel;
import com.yrootlab.onmaru.community.region.RegionProjection;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class JdbcReviewRegions {
    private final DataSource source;

    public JdbcReviewRegions(DataSource source) {
        this.source = source;
    }

    public List<RegionProjection> load() {
        try (var connection = source.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT r.code, parent.code AS parent_code, r.name, r.level
                     FROM onmaru.catalog_regions r
                     LEFT JOIN onmaru.catalog_regions parent
                       ON parent.id = r.parent_id AND parent.active AND parent.level = 'SIDO'
                     WHERE r.active AND (r.level = 'SIDO'
                         OR (r.level = 'SIGUNGU' AND parent.id IS NOT NULL))
                     """);
             var rows = statement.executeQuery()) {
            var result = new ArrayList<RegionProjection>();
            while (rows.next()) {
                result.add(new RegionProjection(rows.getString("code"), rows.getString("parent_code"),
                        rows.getString("name"), "SIDO".equals(rows.getString("level"))
                                ? RegionLevel.PROVINCE : RegionLevel.CITY));
            }
            return List.copyOf(result);
        } catch (SQLException exception) {
            throw new IllegalStateException("VisitReview region registry lookup failed", exception);
        }
    }
}
