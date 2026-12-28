package com.yrootlab.onmaru.web.home;

import com.fasterxml.jackson.databind.JsonNode;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiHttpClient;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiParseResult;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiUriBuilder;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

final class TourApiHomeFestivalQueryService implements HomeFestivalQueryService {
    private static final Duration CACHE_TTL = Duration.ofHours(1);
    private static final DateTimeFormatter TOUR_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private final TourApiHttpClient client;
    private final TourApiUriBuilder uris;
    private final Clock clock;
    private volatile CacheEntry cache;

    TourApiHomeFestivalQueryService(TourApiHttpClient client, TourApiUriBuilder uris, Clock clock) {
        this.client = Objects.requireNonNull(client);
        this.uris = Objects.requireNonNull(uris);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public List<HomeFestivalItem> list() {
        var now = clock.instant();
        var existing = cache;
        if (existing != null && now.isBefore(existing.expiresAt())) return existing.items();
        synchronized (this) {
            existing = cache;
            now = clock.instant();
            if (existing != null && now.isBefore(existing.expiresAt())) return existing.items();
            var today = LocalDate.now(clock);
            try {
                TourApiParseResult result = client.get("searchFestival2",
                        uris.searchFestival(today.minusDays(90).format(TOUR_DATE), 1, 1000));
                if (result.kind() != com.yrootlab.onmaru.tourism.catalog.client.TourApiOutcomeKind.SUCCESS) {
                    throw new HomeFestivalUnavailableException();
                }
                List<HomeFestivalItem> items = result.page().items().stream()
                        .map(record -> item(record.fields()))
                        .filter(item -> item.id() != null && !item.id().isBlank()
                                && item.name() != null && !item.name().isBlank()
                                && isOngoingOrUpcoming(item, today))
                        .sorted(Comparator.comparing(HomeFestivalItem::eventStartDate,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                        .limit(50)
                        .toList();
                cache = new CacheEntry(items, now.plus(CACHE_TTL));
                return items;
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
                throw new HomeFestivalUnavailableException();
            }
        }
    }

    private boolean isOngoingOrUpcoming(HomeFestivalItem item, LocalDate today) {
        if (item.eventEndDate() == null) return false;
        try {
            return !LocalDate.parse(item.eventEndDate(), TOUR_DATE).isBefore(today);
        } catch (java.time.format.DateTimeParseException ignored) {
            return false;
        }
    }

    private HomeFestivalItem item(JsonNode fields) {
        return new HomeFestivalItem(text(fields, "contentid"), text(fields, "title"), "FESTIVAL",
                number(fields, "mapy"), number(fields, "mapx"), first(fields, "addr1", "addr2"),
                first(fields, "firstimage", "firstimage2"), text(fields, "eventstartdate"),
                text(fields, "eventenddate"));
    }

    private static String text(JsonNode fields, String key) {
        JsonNode value = fields.get(key);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private static String first(JsonNode fields, String first, String second) {
        String value = text(fields, first);
        return value == null ? text(fields, second) : value;
    }

    private static Double number(JsonNode fields, String key) {
        String value = text(fields, key);
        if (value == null) return null;
        try { return Double.valueOf(value); }
        catch (NumberFormatException ignored) { return null; }
    }

    private record CacheEntry(List<HomeFestivalItem> items, java.time.Instant expiresAt) { }
}
