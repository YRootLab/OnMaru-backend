package com.yrootlab.onmaru.persistence.catalog;

import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoBounds;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoCategory;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoCategoryMapping;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoPoint;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoProjectionPublication;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoRenderMode;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoSnapshot;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoSnapshotResolver;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportItem;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportQuery;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportResponse;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportStore;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * SQL-backed map viewport read model. Every mode is served from W1 projections;
 * the source catalog is never materialized in the JVM.
 */
public final class JdbcMapViewportQueryRepository implements MapInfoViewportStore, MapInfoSnapshotResolver {

    private static final String DATASET = "kto-korean-tour";
    private static final String PROFILE_VERSION = "map-zoom-v2";
    private static final String PUBLICATION = "map_place_read_projection";

    private final DataSource dataSource;
    private final Duration statementTimeout;

    public JdbcMapViewportQueryRepository(DataSource dataSource) {
        this(dataSource, Duration.ofMillis(1500));
    }

    public JdbcMapViewportQueryRepository(DataSource dataSource, Duration statementTimeout) {
        this.dataSource = Objects.requireNonNull(dataSource);
        this.statementTimeout = Objects.requireNonNull(statementTimeout);
    }

    @Override
    public MapInfoViewportResponse find(MapInfoViewportQuery query) {
        var requestedMode = mode(query.zoomLevel());
        try (var connection = dataSource.getConnection()) {
            connection.setReadOnly(true);
            try (var timeout = connection.createStatement()) {
                timeout.execute("SET statement_timeout = '" + statementTimeout.toMillis() + "ms'");
            }
            var snapshot = snapshot(connection, query.snapshotId());
            var publication = publication(connection, snapshot.id());
            var total = totalCount(connection, snapshot.id(), query);
            var mode = requestedMode == MapInfoRenderMode.PLACE && query.zoomLevel() > 1 && total > query.limit()
                    ? MapInfoRenderMode.CLUSTER : requestedMode;
            var items = switch (mode) {
                case PLACE -> places(connection, snapshot.id(), query);
                case CLUSTER -> query.zoomLevel() <= 7 && total <= 10000
                        ? hexagons(connection, snapshot.id(), query)
                        : clusters(connection, snapshot.id(), query);
                case DISTRICT, REGION -> regions(connection, snapshot.id(), query, mode);
            };
            if (mode == MapInfoRenderMode.DISTRICT && items.size() > query.limit()) {
                mode = MapInfoRenderMode.REGION;
                items = regions(connection, snapshot.id(), query, mode);
            }
            if ((mode == MapInfoRenderMode.DISTRICT || mode == MapInfoRenderMode.REGION)
                    && (items.size() > query.limit()
                    || items.stream().mapToLong(MapInfoViewportItem::count).sum() != total)) {
                mode = MapInfoRenderMode.CLUSTER;
                items = query.zoomLevel() <= 10 && total <= 10000
                        ? hexagons(connection, snapshot.id(), query)
                        : clusters(connection, snapshot.id(), query);
            }
            var representedCount = items.stream().mapToLong(MapInfoViewportItem::count).sum();
            var coverage = representedCount < total ? "PARTIAL" : "COMPLETE";
            return new MapInfoViewportResponse(
                    "1.0", mode, PROFILE_VERSION, snapshot, total, items,
                    MapInfoCategoryMapping.applied(query.category()), coverage, query.bbox(), publication);
        } catch (SQLException exception) {
            throw new IllegalStateException("failed to query map information viewport", exception);
        }
    }

    @Override
    public MapInfoSnapshot currentSnapshot() {
        try (var connection = dataSource.getConnection()) {
            return snapshot(connection, null);
        } catch (SQLException exception) {
            throw new IllegalStateException("failed to resolve active map snapshot", exception);
        }
    }

    private MapInfoRenderMode mode(int zoom) {
        if (zoom <= 3) return MapInfoRenderMode.PLACE;
        if (zoom <= 7) return MapInfoRenderMode.CLUSTER;
        if (zoom <= 10) return MapInfoRenderMode.DISTRICT;
        return MapInfoRenderMode.REGION;
    }

    private int targetZoomLevel(MapInfoRenderMode mode, int zoomLevel) {
        return mode == MapInfoRenderMode.PLACE
                ? Math.min(zoomLevel, 3)
                : Math.max(1, zoomLevel - 1);
    }

    private MapInfoSnapshot snapshot(Connection connection, String requested) throws SQLException {
        UUID requestedId = requested == null ? null : UUID.fromString(requested);
        String sql = """
                SELECT revision.id, revision.published_at, revision.status::varchar
                FROM onmaru.catalog_active_datasets active
                JOIN onmaru.catalog_dataset_revisions revision ON revision.id = active.revision_id
                WHERE active.dataset = ? AND revision.status = 'PUBLISHED'
                  AND (?::uuid IS NULL OR revision.id = ?::uuid)
                """;
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, DATASET);
            if (requestedId == null) statement.setNull(2, java.sql.Types.OTHER);
            else statement.setObject(2, requestedId);
            if (requestedId == null) statement.setNull(3, java.sql.Types.OTHER);
            else statement.setObject(3, requestedId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalStateException("published map snapshot is unavailable");
                return new MapInfoSnapshot(
                        rows.getObject(1, UUID.class).toString(),
                        rows.getObject(2, java.time.OffsetDateTime.class).toInstant(),
                        rows.getString(3));
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("snapshot id is not a UUID", exception);
        }
    }

    private MapInfoProjectionPublication publication(Connection connection, String revisionId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT projection_name, revision_id, published_at, checksum, row_count, mapping_version
                FROM onmaru.map_projection_publications
                WHERE revision_id = ?::uuid AND projection_name = ?
                """)) {
            statement.setString(1, revisionId);
            statement.setString(2, PUBLICATION);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalStateException("map projection publication is unavailable");
                return new MapInfoProjectionPublication(
                        rows.getString(1), rows.getObject(2, UUID.class).toString(),
                        rows.getObject(3, java.time.OffsetDateTime.class).toInstant(),
                        rows.getString(4), rows.getLong(5), rows.getString(6));
            }
        }
    }

    private long totalCount(Connection connection, String revisionId, MapInfoViewportQuery query) throws SQLException {
        var sql = """
                SELECT count(*)
                FROM onmaru.map_place_read_projection place
                WHERE place.revision_id = ?::uuid
                  AND place.status = 'ACTIVE'
                  AND place.location_geom && ST_MakeEnvelope(?, ?, ?, ?, 4326)
                  AND (? = 'ALL' OR upper(place.display_category) = ANY (?) OR EXISTS (
                      SELECT 1 FROM onmaru.map_place_category_projection category
                      WHERE category.revision_id = place.revision_id
                        AND category.place_id = place.place_id
                        AND category.canonical_category = ANY (?)))
                  AND (? IS NULL OR place.sido_code = ? OR place.sigungu_code = ?)
                """;
        try (var statement = connection.prepareStatement(sql)) {
            int i = 1;
            statement.setString(i++, revisionId);
            bindBbox(statement, i, query.bbox()); i += 4;
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i++, query);
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setString(i, query.regionCode());
            try (var rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    private List<MapInfoViewportItem> places(Connection connection, String revisionId, MapInfoViewportQuery query)
            throws SQLException {
        var sql = """
                SELECT place.public_id, place.name, place.display_category,
                       ST_Y(place.location_geom), ST_X(place.location_geom)
                FROM onmaru.map_place_read_projection place
                WHERE place.revision_id = ?::uuid AND place.status = 'ACTIVE'
                  AND place.location_geom && ST_MakeEnvelope(?, ?, ?, ?, 4326)
                  AND (? = 'ALL' OR upper(place.display_category) = ANY (?) OR EXISTS (
                      SELECT 1 FROM onmaru.map_place_category_projection category
                      WHERE category.revision_id = place.revision_id
                        AND category.place_id = place.place_id
                        AND category.canonical_category = ANY (?)))
                  AND (? IS NULL OR place.sido_code = ? OR place.sigungu_code = ?)
                ORDER BY place.location_geom <-> ST_SetSRID(ST_MakePoint(?, ?),4326), place.place_id
                LIMIT ?
                """;
        var items = new ArrayList<MapInfoViewportItem>();
        try (var statement = connection.prepareStatement(sql)) {
            int i = 1;
            statement.setString(i++, revisionId);
            bindBbox(statement, i, query.bbox()); i += 4;
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i++, query);
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setDouble(i++, (query.bbox().west() + query.bbox().east()) / 2);
            statement.setDouble(i++, (query.bbox().south() + query.bbox().north()) / 2);
            statement.setInt(i, query.limit());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    var category = rows.getString(3);
                    items.add(new MapInfoViewportItem(
                            "PLACE", rows.getString(1), rows.getString(2),
                            new MapInfoPoint(rows.getDouble(4), rows.getDouble(5)), null, 1,
                            Map.of(category, 1L), targetZoomLevel(MapInfoRenderMode.PLACE, query.zoomLevel()), rows.getString(1), category, null));
                }
            }
        }
        return List.copyOf(items);
    }

    private List<MapInfoViewportItem> hexagons(Connection connection, String revisionId, MapInfoViewportQuery query)
            throws SQLException {
        var sql = """
                SELECT place.display_category, ST_Y(place.location_geom), ST_X(place.location_geom), place.public_id, place.name
                FROM onmaru.map_place_read_projection place
                WHERE place.revision_id = ?::uuid AND place.status = 'ACTIVE'
                  AND place.location_geom && ST_MakeEnvelope(?, ?, ?, ?, 4326)
                  AND (? = 'ALL' OR upper(place.display_category) = ANY (?) OR EXISTS (
                      SELECT 1 FROM onmaru.map_place_category_projection category
                      WHERE category.revision_id = place.revision_id
                        AND category.place_id = place.place_id
                        AND category.canonical_category = ANY (?)))
                  AND (? IS NULL OR place.sido_code = ? OR place.sigungu_code = ?)
                """;
        var grid = new MapHexagons(query.zoomLevel());
        try (var statement = connection.prepareStatement(sql)) {
            int i = 1;
            statement.setString(i++, revisionId);
            bindBbox(statement, i, query.bbox()); i += 4;
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i++, query);
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) grid.add(rows.getString(4), rows.getString(5), rows.getString(1), rows.getDouble(2), rows.getDouble(3));
            }
        }
        return grid.items(query.limit());
    }

    private List<MapInfoViewportItem> clusters(Connection connection, String revisionId, MapInfoViewportQuery query)
            throws SQLException {
        double width = query.bbox().east() - query.bbox().west();
        double height = query.bbox().north() - query.bbox().south();
        int cellsPerAxis = Math.max(1, (int) Math.floor(Math.sqrt(query.limit())));
        double cell = Math.nextUp(Math.max(width, height)) / cellsPerAxis;
        // Keep one row per place for bounds and centroids. Join the many-to-many
        // category table only for the histogram, without sorting PostGIS geometries.
        var sql = """
                WITH candidates AS (
                    SELECT place.revision_id, place.place_id, place.public_id, place.name, place.display_category,
                           ST_X(place.location_geom) AS x, ST_Y(place.location_geom) AS y,
                           floor((ST_X(place.location_geom) - ?) / ?) AS gx,
                           floor((ST_Y(place.location_geom) - ?) / ?) AS gy
                    FROM onmaru.map_place_read_projection place
                    WHERE place.revision_id = ?::uuid AND place.status = 'ACTIVE'
                      AND place.location_geom && ST_MakeEnvelope(?, ?, ?, ?, 4326)
                      AND (? = 'ALL' OR upper(place.display_category) = ANY (?) OR EXISTS (
                          SELECT 1 FROM onmaru.map_place_category_projection mc
                          WHERE mc.revision_id=place.revision_id AND mc.place_id=place.place_id
                            AND mc.canonical_category=ANY (?)))
                      AND (? IS NULL OR place.sido_code = ? OR place.sigungu_code = ?)
                ), grouped AS (
                    SELECT gx, gy, count(*) AS count, max(public_id) AS public_id,
                           max(name) AS name, max(display_category) AS display_category,
                           avg(x) AS cx, avg(y) AS cy, min(x) AS west, min(y) AS south,
                           max(x) AS east, max(y) AS north
                    FROM candidates GROUP BY gx, gy
                    ORDER BY gx, gy LIMIT ?
                ), category_grouped AS (
                    SELECT gx, gy, CASE WHEN ? = 'HANOK' THEN upper(c.display_category)
                                   ELSE coalesce(mc.canonical_category, upper(c.display_category)) END AS category_key,
                           count(*) AS category_count
                    FROM candidates c
                    LEFT JOIN onmaru.map_place_category_projection mc
                      ON mc.revision_id=c.revision_id AND mc.place_id=c.place_id AND ? <> 'HANOK'
                    WHERE ? IN ('ALL','HANOK') OR upper(c.display_category)=ANY (?) OR mc.canonical_category=ANY (?)
                    GROUP BY gx, gy, category_key
                )
                SELECT grouped.gx, grouped.gy, grouped.count, grouped.cy, grouped.cx,
                       grouped.west, grouped.south, grouped.east, grouped.north,
                       category_grouped.category_key, category_grouped.category_count,
                       grouped.public_id, grouped.name, grouped.display_category
                FROM grouped
                JOIN category_grouped ON category_grouped.gx = grouped.gx AND category_grouped.gy = grouped.gy
                ORDER BY grouped.gx, grouped.gy, category_grouped.category_key
                """;
        var aggregates = new LinkedHashMap<String, ClusterAggregate>();
        try (var statement = connection.prepareStatement(sql)) {
            int i = 1;
            statement.setDouble(i++, query.bbox().west()); statement.setDouble(i++, cell);
            statement.setDouble(i++, query.bbox().south()); statement.setDouble(i++, cell);
            statement.setString(i++, revisionId);
            bindBbox(statement, i, query.bbox()); i += 4;
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i++, query);
            statement.setString(i++, query.regionCode()); statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setInt(i++, query.limit());
            statement.setString(i++, query.category().name());
            statement.setString(i++, query.category().name());
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i, query);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    int gx = rows.getInt(1), gy = rows.getInt(2);
                    String id = "cluster:" + query.zoomLevel() + ":" + gx + ":" + gy;
                    var aggregate = aggregates.get(id);
                    if (aggregate == null) {
                        aggregate = new ClusterAggregate(id, rows.getLong(3),
                                new MapInfoPoint(rows.getDouble(4), rows.getDouble(5)),
                                new MapInfoBounds(rows.getDouble(6), rows.getDouble(7), rows.getDouble(8), rows.getDouble(9)),
                                rows.getString(12), rows.getString(13), rows.getString(14));
                        aggregates.put(id, aggregate);
                    }
                    aggregate.categoryCounts.put(rows.getString(10), rows.getLong(11));
                }
            }
        }
        return aggregates.values().stream().map(aggregate -> aggregate.count == 1
                ? new MapInfoViewportItem(
                    "PLACE", aggregate.publicId, aggregate.name, aggregate.center, null, 1,
                    aggregate.categoryCounts, targetZoomLevel(MapInfoRenderMode.PLACE, query.zoomLevel()),
                    aggregate.publicId, aggregate.displayCategory, null)
                : new MapInfoViewportItem(
                    "CLUSTER", aggregate.id, null, aggregate.center, aggregate.bounds, aggregate.count,
                    aggregate.categoryCounts, targetZoomLevel(MapInfoRenderMode.CLUSTER, query.zoomLevel()), null, null, null)).toList();
    }

    private List<MapInfoViewportItem> regions(
            Connection connection, String revisionId, MapInfoViewportQuery query, MapInfoRenderMode mode)
            throws SQLException {
        String placeRegionColumn = mode == MapInfoRenderMode.DISTRICT ? "sigungu_code" : "sido_code";
        var sql = """
                WITH candidates AS (
                    SELECT place.%s AS region_code, place.place_id, place.revision_id, place.display_category,
                           ST_X(place.location_geom) AS x, ST_Y(place.location_geom) AS y
                    FROM onmaru.map_place_read_projection place
                    WHERE place.revision_id = ?::uuid
                      AND place.status = 'ACTIVE'
                      AND place.%s IS NOT NULL
                      AND place.location_geom && ST_MakeEnvelope(?, ?, ?, ?, 4326)
                      AND (? = 'ALL' OR upper(place.display_category) = ANY (?) OR EXISTS (
                          SELECT 1 FROM onmaru.map_place_category_projection mc
                          WHERE mc.revision_id=place.revision_id AND mc.place_id=place.place_id
                            AND mc.canonical_category=ANY (?)))
                      AND (? IS NULL OR place.sido_code = ? OR place.sigungu_code = ?)
                ), region_counts AS (
                    SELECT region_code, count(*) AS place_count,
                           avg(x) AS cx, avg(y) AS cy, min(x) AS west, min(y) AS south,
                           max(x) AS east, max(y) AS north
                    FROM candidates GROUP BY region_code
                ), aggregates AS (
                    SELECT region_code, CASE WHEN ? = 'HANOK' THEN upper(c.display_category)
                                   ELSE coalesce(mc.canonical_category, upper(c.display_category)) END AS category_key,
                           count(*) AS category_count
                    FROM candidates c
                    LEFT JOIN onmaru.map_place_category_projection mc
                      ON mc.revision_id=c.revision_id AND mc.place_id=c.place_id AND ? <> 'HANOK'
                    WHERE ? IN ('ALL','HANOK') OR upper(c.display_category)=ANY (?) OR mc.canonical_category=ANY (?)
                    GROUP BY region_code, category_key
                )
                SELECT aggregates.region_code, coalesce(display_name.name, region.name, '이 지역'),
                       region_counts.cy, region_counts.cx,
                       region_counts.west, region_counts.south,
                       region_counts.east, region_counts.north,
                       aggregates.category_count, aggregates.category_key, region_counts.place_count
                FROM aggregates
                JOIN region_counts ON region_counts.region_code = aggregates.region_code
                LEFT JOIN onmaru.catalog_regions region
                  ON region.code = aggregates.region_code AND region.active
                LEFT JOIN onmaru.map_region_display_names display_name
                  ON display_name.provider_code = CASE
                      WHEN aggregates.region_code ~ '^[0-9]+:[0-9]+$' THEN
                          CASE WHEN length(split_part(aggregates.region_code, ':', 2)) >= 5
                               THEN split_part(aggregates.region_code, ':', 2)
                               ELSE split_part(aggregates.region_code, ':', 1)
                                    || lpad(split_part(aggregates.region_code, ':', 2), 3, '0') END
                      ELSE aggregates.region_code END
                ORDER BY aggregates.region_code, aggregates.category_key
                """.formatted(placeRegionColumn, placeRegionColumn);
        Map<String, Aggregate> aggregates = new LinkedHashMap<>();
        try (var statement = connection.prepareStatement(sql)) {
            int i = 1;
            statement.setString(i++, revisionId);
            bindBbox(statement, i, query.bbox()); i += 4;
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i++, query);
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.regionCode());
            statement.setString(i++, query.category().name());
            statement.setString(i++, query.category().name());
            statement.setString(i++, query.category().name());
            bindCategoryArray(connection, statement, i++, query);
            bindCategoryArray(connection, statement, i, query);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    var code = rows.getString(1);
                    var aggregate = aggregates.get(code);
                    if (aggregate == null) {
                        aggregate = new Aggregate(
                                code, rows.getString(2),
                                new MapInfoPoint(rows.getDouble(3), rows.getDouble(4)),
                                new MapInfoBounds(rows.getDouble(5), rows.getDouble(6), rows.getDouble(7), rows.getDouble(8)),
                                rows.getLong(11));
                        aggregates.put(code, aggregate);
                    }
                    aggregate.categoryCounts.put(rows.getString(10), rows.getLong(9));
                }
            }
        }
        return aggregates.values().stream().map(aggregate -> new MapInfoViewportItem(
                mode.name(), mode.name().toLowerCase() + ":" + aggregate.code, aggregate.name,
                aggregate.center, aggregate.bounds, aggregate.count,
                aggregate.categoryCounts, targetZoomLevel(mode, query.zoomLevel()), null, null, aggregate.code)).toList();
    }

    private void bindBbox(PreparedStatement statement, int index, MapInfoBounds bbox) throws SQLException {
        statement.setDouble(index, bbox.west()); statement.setDouble(index + 1, bbox.south());
        statement.setDouble(index + 2, bbox.east()); statement.setDouble(index + 3, bbox.north());
    }

    private void bindCategoryArray(Connection connection, PreparedStatement statement, int index,
                                   MapInfoViewportQuery query) throws SQLException {
        var categories = MapInfoCategoryMapping.queryValues(query.category());
        statement.setArray(index, connection.createArrayOf("varchar", categories.toArray(String[]::new)));
    }

    private static final class Aggregate {
        private final String code;
        private final String name;
        private final MapInfoPoint center;
        private final MapInfoBounds bounds;
        private final long count;
        private final Map<String, Long> categoryCounts = new LinkedHashMap<>();

        private Aggregate(String code, String name, MapInfoPoint center, MapInfoBounds bounds, long count) {
            this.code = code; this.name = name; this.center = center; this.bounds = bounds; this.count = count;
        }
    }

    private static final class ClusterAggregate {
        private final String id;
        private final long count;
        private final MapInfoPoint center;
        private final MapInfoBounds bounds;
        private final String publicId;
        private final String name;
        private final String displayCategory;
        private final Map<String, Long> categoryCounts = new LinkedHashMap<>();

        private ClusterAggregate(String id, long count, MapInfoPoint center, MapInfoBounds bounds,
                                 String publicId, String name, String displayCategory) {
            this.id = id; this.count = count; this.center = center; this.bounds = bounds;
            this.publicId = publicId; this.name = name; this.displayCategory = displayCategory;
        }
    }
}
