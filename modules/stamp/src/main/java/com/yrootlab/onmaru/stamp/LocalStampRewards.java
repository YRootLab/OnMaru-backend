package com.yrootlab.onmaru.stamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public final class LocalStampRewards implements StampRewards {
    private final Map<UUID, Set<LocalDate>> days = new HashMap<>();
    private final Map<UUID, Map<String, Instant>> claims = new HashMap<>();
    private final Map<UUID, Map<String, String>> equipment = new HashMap<>();
    private final Map<UUID, Listening> playback = new HashMap<>();
    private final Map<UUID, Set<UUID>> completed = new HashMap<>();
    private final CheckInPlaceLookup places;

    public LocalStampRewards(CheckInPlaceLookup places) {
        this.places = places;
    }

    public synchronized void credit(UUID member, Instant at) {
        days.computeIfAbsent(member, k -> new HashSet<>()).add(at.atZone(KOREA).toLocalDate());
    }

    public synchronized void clear() {
        days.clear();
        claims.clear();
        equipment.clear();
        playback.clear();
        completed.clear();
    }

    public Eligibility eligibility(List<String> ids) {
        return new Eligibility(ids.stream().map(id -> places.verify(id, 0, 0).map(p -> new Candidate(id, true,
                StampCatalogDefaults.regionRules().stream().filter(r -> r.matches(p.regionCode()))
                        .map(StampRegionRule::stampCode).distinct().toList(), "ELIGIBLE"))
                .orElseGet(() -> new Candidate(id, false, List.of(), "NOT_FOUND"))).toList());
    }

    public synchronized Progress visit(UUID member, Instant now) {
        credit(member, now);
        return progress(member, now);
    }

    public synchronized Progress progress(UUID member, Instant now) {
        var dates = days.getOrDefault(member, Set.of());
        var owned = claims.getOrDefault(member, Map.of());
        var current = equipment.getOrDefault(member, Map.of());
        return new Progress(dates.size(), dates.contains(now.atZone(KOREA).toLocalDate()), List.of(
                Gift.of("smile_profile", "PROFILE", 30, dates.size(), owned.get("smile_profile"),
                        current.containsKey("PROFILE")),
                Gift.of("hanok_cover", "COVER", 90, dates.size(), owned.get("hanok_cover"),
                        current.containsKey("COVER")),
                Gift.of("travel_postcard", "POSTCARD", 120, dates.size(), owned.get("travel_postcard"), false)));
    }

    public synchronized Result change(UUID member, Change change, Instant now) {
        var before = progress(member, now);
        boolean created = change.validate(before);
        if (created) claims.computeIfAbsent(member, k -> new HashMap<>()).put(change.code(), now);
        if (change.equip() && (created || change.slot() != null)) {
            var slots = equipment.computeIfAbsent(member, k -> new HashMap<>());
            if (change.code() == null) slots.remove(change.slot());
            else slots.put(before.gift(change.code()).slot(), change.code());
        }
        return new Result(created, progress(member, now));
    }

    public synchronized Listening listen(UUID member, UUID session, String story, int position, int duration, Instant now) {
        var next = Listening.advance(playback.get(member), session, story, position, duration, now);
        playback.put(member, next);
        if (next.completed() && completed.computeIfAbsent(member, k -> new HashSet<>()).add(session)) credit(member, now);
        return next;
    }
}
