package com.yrootlab.onmaru.catalog.application.query.journey;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Server-resolved map projection IDs only. Never use client/LLM coordinates or names. */
public final class PlannerMapCandidates {
    private final PlaceQueryPort places;

    public PlannerMapCandidates(PlaceQueryPort places) {
        this.places = Objects.requireNonNull(places);
    }

    public record Candidate(String placeId, String name, String category, double latitude, double longitude) {}

    public List<Candidate> select(String region, String category, List<String> visibleIds,
                                  Set<String> approvedIds, Set<String> excludedIds) {
        if (region == null || region.isBlank() || category == null || category.isBlank()) {
            return List.of();
        }
        var allowed = visibleIds.stream()
                .filter(id -> id != null && id.length() <= 128 && id.matches("p-(?!ext-)[a-z0-9]+(-[a-z0-9]+)*"))
                .filter(approvedIds::contains)
                .filter(id -> !excludedIds.contains(id))
                .distinct().limit(100).toList();
        if (allowed.isEmpty()) {
            return List.of();
        }
        var result = new LinkedHashMap<String, Candidate>();
        for (var item : places.lookupApprovedPlaces(region, category, allowed, List.of(), 5)) {
            if (item.placeId() == null || !allowed.contains(item.placeId())
                    || !region.equals(item.regionCode()) || !category.equals(item.category())
                    || item.latitude() == null || item.longitude() == null
                    || !(Math.abs(item.latitude()) <= 90 && Math.abs(item.longitude()) <= 180)
                    || item.name() == null || item.name().isBlank()) {
                continue;
            }
            result.putIfAbsent(item.placeId(), new Candidate(item.placeId(), item.name(), item.category(),
                    item.latitude(), item.longitude()));
            if (result.size() == 5) {
                break;
            }
        }
        return List.copyOf(result.values());
    }
}
