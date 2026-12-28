package com.yrootlab.onmaru.persistence.catalog;

import com.uber.h3core.H3Core;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoPoint;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportItem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Group only the current viewport. Coarsen whole cells rather than truncating their counts. */
final class MapHexagons {
    private static final H3Core H3 = load();
    private final int resolution;
    private final int targetLevel;
    private final Map<Long, Cell> cells = new TreeMap<>();

    MapHexagons(int level) {
        resolution = level <= 7 ? Math.max(7, 13 - level) : Math.max(4, 14 - level);
        targetLevel = level > 7 ? level - 2 : Math.min(3, Math.max(1, level - 1));
    }

    private static H3Core load() {
        try {
            return H3Core.newInstance();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    void add(String publicId, String name, String category, double lat, double lng) {
        var id = H3.latLngToCell(lat, lng, resolution);
        var cell = cells.computeIfAbsent(id, ignored -> new Cell());
        cell.lat += lat;
        cell.lng += lng;
        cell.count++;
        if (cell.count <= 2) cell.places.add(new Place(publicId, name, category, lat, lng));
        else cell.places.clear();
        cell.categories.merge(category, 1L, Long::sum);
    }

    List<MapInfoViewportItem> items(int limit) {
        Map<Long, Cell> grid = cells;
        for (int r = resolution - 1; r >= 0 && grid.size() > limit; r--) {
            var parents = new TreeMap<Long, Cell>();
            for (var entry : grid.entrySet()) {
                long parent = H3.cellToParent(entry.getKey(), r);
                parents.computeIfAbsent(parent, ignored -> new Cell()).merge(entry.getValue());
            }
            grid = parents;
        }
        var result = new ArrayList<MapInfoViewportItem>();
        int spare = limit - grid.size();
        for (var entry : grid.entrySet()) {
            var cell = entry.getValue();
            // Reserve one marker per cell before expanding pairs.
            if (cell.count == 1 || (cell.count == 2 && spare > 0
                    && !cell.places.getFirst().samePoint(cell.places.getLast()))) {
                if (cell.count == 2) spare--;
                for (var place : cell.places) {
                    result.add(new MapInfoViewportItem("PLACE", place.id, place.name,
                            new MapInfoPoint(place.lat, place.lng), null, 1,
                            Map.of(place.category, 1L), targetLevel, place.id, place.category, null));
                }
            } else {
                result.add(new MapInfoViewportItem("CLUSTER", H3.h3ToString(entry.getKey()), "주변 장소",
                        new MapInfoPoint(cell.lat / cell.count, cell.lng / cell.count), null,
                        cell.count, cell.categories, targetLevel, null, null, null));
            }
        }
        return List.copyOf(result);
    }

    private record Place(String id, String name, String category, double lat, double lng) {
        boolean samePoint(Place other) {
            return lat == other.lat && lng == other.lng;
        }
    }

    private static final class Cell {
        final List<Place> places = new ArrayList<>(2);
        double lat;
        double lng;
        long count;
        final Map<String, Long> categories = new TreeMap<>();

        void merge(Cell child) {
            lat += child.lat;
            lng += child.lng;
            count += child.count;
            if (count <= 2) places.addAll(child.places);
            else places.clear();
            child.categories.forEach((key, n) -> categories.merge(key, n, Long::sum));
        }
    }
}
