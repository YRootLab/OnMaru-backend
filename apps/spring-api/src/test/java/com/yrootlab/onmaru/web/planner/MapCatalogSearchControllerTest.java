package com.yrootlab.onmaru.web.planner;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapCatalogSearchControllerTest {
    @Test void nationwideRequiresSearchAndLimitsPages() {
        assertTrue(MapCatalogSearchController.request("전주","ALL",3,null,null,null).path("scope").isMissingNode());
        for (String query : new String[]{"","전  !","%_","A".repeat(81)}) {
            assertThrows(PlanDb.Failure.class, () -> MapCatalogSearchController.request(query,"ALL",1,null,null,null));
        }
        assertThrows(PlanDb.Failure.class, () -> MapCatalogSearchController.request("전주","ALL",4,null,null,null));
    }

    @Test void nearbyRequiresCompleteValidScope() {
        for (int radius : new int[]{3000, 5000}) {
            assertEquals(radius, MapCatalogSearchController.request("", "ALL", 1, 36.32, 127.38, radius)
                    .at("/scope/radiusM").asInt());
        }
        assertEquals("NEARBY",MapCatalogSearchController.request("","CAFE",1,35.8,127.1,500).at("/scope/type").asText());
        assertThrows(PlanDb.Failure.class, () -> MapCatalogSearchController.request("","CAFE",1,35.8,null,500));
        assertThrows(PlanDb.Failure.class, () -> MapCatalogSearchController.request("","CAFE",1,35.8,127.1,50000));
        assertThrows(PlanDb.Failure.class, () -> MapCatalogSearchController.request("","USER",1,35.8,127.1,300));
    }
}
