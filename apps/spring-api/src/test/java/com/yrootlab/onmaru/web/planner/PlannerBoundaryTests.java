package com.yrootlab.onmaru.web.planner;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlannerBoundaryTests {
    @Test void diaryRequiresFourScenesWithValidImageAndLength() {
        var scenes=PlanDb.JSON.createArrayNode();
        for(int i=0;i<4;i++){
            assertNull(PlannerDiaryWorker.validate(scenes));
            scenes.addObject().put("title","여행").put("body","길".repeat(500)).put("imageUrl","https://example.test/picture");
        }
        assertEquals(scenes,PlannerDiaryWorker.validate(scenes));
        var first=(com.fasterxml.jackson.databind.node.ObjectNode)scenes.get(0);
        first.put("imageUrl","file:///picture");
        assertNull(PlannerDiaryWorker.validate(scenes));
        first.put("imageUrl","https://example.test/image").put("body","길".repeat(901));
        assertNull(PlannerDiaryWorker.validate(scenes));
    }

    @Test void rejectUnexpectedExternalLinkAndMalformedPage(){
        var page=PlanDb.JSON.createObjectNode();
        assertThrows(PlanDb.Failure.class,()->PlannerExternal.project(page,1));
        page.putObject("meta").put("is_end",false);
        var item=page.putArray("documents").addObject().put("place_name","검증").put("place_url","https://example.test/123");
        assertThrows(PlanDb.Failure.class,()->PlannerExternal.project(page,1));
        item.put("place_url","http://place.map.kakao.com/123");
        assertFalse(PlannerExternal.project(page,3).get("hasMore").asBoolean());
    }
}
