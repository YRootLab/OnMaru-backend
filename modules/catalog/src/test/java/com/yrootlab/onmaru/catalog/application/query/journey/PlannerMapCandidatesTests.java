package com.yrootlab.onmaru.catalog.application.query.journey;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlannerMapCandidatesTests {
    private ApprovedPlaceLookupItem place(String id, double lat) {
        return new ApprovedPlaceLookupItem(id, "한옥", "HANOK", "주소", "11", lat, 127.0);
    }

    @Test
    void emptyIntersectionNeverFallsBackToGlobalSearch() {
        var service = new PlannerMapCandidates((r, c, n) -> { throw new AssertionError(); });
        assertThat(service.select("11", "HANOK", List.of("p-x"), Set.of("p-y"), Set.of())).isEmpty();
    }

    @Test
    void enforcesMapAndGrantEvenIfReaderIgnoresFilters() {
        var service = new PlannerMapCandidates((r, c, n) -> List.of(
                place("p-x", 37), place("p-x", 37), place("p-ext-1", 37),
                place("p-private", 37), place("p-no", 37), place("p-bad", Double.NaN)));
        var ids = List.of("p-x", "p-ext-1", "p-no", "p-bad");
        assertThat(service.select("11", "HANOK", ids, Set.copyOf(ids), Set.of("p-no")))
                .extracting(PlannerMapCandidates.Candidate::placeId).containsExactly("p-x");
    }
}
