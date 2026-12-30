package com.yrootlab.onmaru.web.exploration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.yrootlab.onmaru.web.exploration.ExplorationCurationController.*;

class ExplorationCurationRecoveryTests {
    @Test void validatesBoardIdentityAndMissingRanks() {
        var mapper = new ObjectMapper();
        var board = mapper.createArrayNode();
        var received = mapper.createArrayNode();
        for (int rank = 1; rank <= 5; rank++) board.addObject().put("placeId", "p"+rank).put("rank",rank);
        assertEquals("FAILED", summary(board, received, board).path("status").asText());
        for (int rank : new int[]{5,2,3}) assertTrue(acceptPlace(board, received, board.get(rank-1)));
        assertFalse(acceptPlace(board, received, board.get(1)));
        assertFalse(acceptPlace(board, received, mapper.createObjectNode().put("rank",1).put("placeId","other")));
        var upstream = mapper.createObjectNode();
        upstream.putArray("retryableRanks").add(4);
        var partial = summary(board, received, upstream);
        assertEquals("PARTIAL", partial.path("status").asText());
        assertEquals("[1,4]", partial.path("failedRanks").toString());
        assertEquals("[4]", partial.path("retryableRanks").toString());
        for (int rank : new int[]{4,1}) assertTrue(acceptPlace(board, received, board.get(rank-1)));
        assertEquals(board, received);
        assertEquals("COMPLETE", summary(board, received, upstream).path("status").asText());
    }
}
