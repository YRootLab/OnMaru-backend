package com.yrootlab.onmaru.persistence.catalog;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MapHexagonsTest {
    @Test void districtFallbackUsesCoarserCellsWithoutLosingPlaces() {
        for (int level = 8; level <= 10; level++) {
            var grid = new MapHexagons(level);
            for (int i = 0; i < 153; i++) grid.add("p" + i, "한옥", "HANOK", 36.31, 127.41);
            var cluster = grid.items(32).getFirst();
            assertTrue(cluster.id().startsWith("8" + (14 - level)));
            assertEquals(153, cluster.count());
            assertEquals(level - 2, cluster.targetZoomLevel());
        }
    }

    @Test void sparsePinsShareTheBudgetWithDenseCells() {
        var grid = new MapHexagons(7);
        grid.add("a", "숙소", "STAY", 35.81, 127.15);
        grid.add("b", "찻집", "CAFE", 35.8101, 127.15);
        for (int i = 0; i < 3; i++) grid.add("p" + i, "한옥", "HANOK", 35.87, 127.19);
        grid.add("c", "시장", "MARKET", 35.91, 127.25);
        var items = grid.items(4);
        assertEquals(4, items.size());
        assertEquals(java.util.List.of("a", "b", "c"), items.stream()
                .filter(it -> it.type().equals("PLACE")).map(it -> it.placeId()).sorted().toList());
        assertEquals(3, items.stream().filter(it -> it.type().equals("CLUSTER")).findFirst().orElseThrow().count());
        assertEquals(3, grid.items(3).size());
        assertEquals(6, grid.items(3).stream().mapToLong(it -> it.count()).sum());
    }

    @Test void denseStreetViewZoomsOneLevelAtATime() {
        for (int level : new int[]{2,3}) {
            var grid = new MapHexagons(level);
            for (int i=0; i<89; i++) grid.add("id", "name", "HANOK", 35.81+i*.0001, 127.15);
            var items = grid.items(32);
            assertTrue(items.size() <= 32);
            assertEquals(89, items.stream().mapToLong(it -> it.count()).sum());
            assertEquals(level-1, items.getFirst().targetZoomLevel());
        }
    }

    @Test void nearbyCellsKeepCountsAndTargetIndividualPlaces() {
        for (int level : new int[]{4,5}) {
            var grid = new MapHexagons(level);
            grid.add("id", "name", "CAFE", 35.81, 127.15);
            grid.add("id", "name", "HANOK", 35.81, 127.15);
            var item = grid.items(20).getFirst();
            assertTrue(item.id().startsWith(level == 4 ? "89" : "88"));
            assertEquals(2, item.count());
            assertEquals(3, item.targetZoomLevel());
            assertEquals(2, item.categoryCounts().size());
            for (int i=0; i<100; i++) grid.add("id", "name", "CAFE", 35.81+i*.001,127.15);
            var cells = grid.items(20);
            assertTrue(cells.size() <= 20);
            assertEquals(102, cells.stream().mapToLong(c -> c.count()).sum());
        }
    }
}
