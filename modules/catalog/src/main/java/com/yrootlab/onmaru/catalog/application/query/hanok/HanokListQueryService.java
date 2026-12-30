package com.yrootlab.onmaru.catalog.application.query.hanok;

import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class HanokListQueryService {

    private static final String SCHEMA_VERSION = "1.2";
    private static final String CURSOR_PREFIX = "r1.hanoks.cursor.";
    private static final Instant CURSOR_REFERENCE_NOW = Instant.parse("2026-09-14T08:00:00Z");
    private static final Duration CURSOR_TTL = Duration.ofDays(90);

    private final HanokListStore store;
    private final HanokSavedStateLookup savedStateLookup;

    public HanokListQueryService(HanokListStore store, HanokSavedStateLookup savedStateLookup) {
        this.store = store;
        this.savedStateLookup = savedStateLookup;
    }

    public HanokListPage list(HanokListQuery query) {
        return select(query, null);
    }

    public HanokListPage weekly(HanokListQuery query, Instant now) {
        if (query.cursor() != null) throw new HanokCursorInvalidException();
        var monday = now.atZone(java.time.ZoneId.of("Asia/Seoul")).toLocalDate()
                .with(java.time.DayOfWeek.MONDAY);
        return select(query, Math.floorDiv(monday.toEpochDay(), 7));
    }

    private HanokListPage select(HanokListQuery query, Long week) {
        var cursor = decodeCursor(query.cursor());
        var normalizedKeyword = normalize(query.keyword());
        var allFiltered = store.findPublishedSnapshot().stream()
                .filter(projection -> projection.status() == HanokListStatus.PUBLIC)
                .filter(projection -> query.includeHanokCafe() || projection.category() != HanokListCategory.HANOK_CAFE)
                .filter(projection -> matchesKeyword(projection, normalizedKeyword))
                .filter(projection -> query.regionCode() == null || query.regionCode().equals(projection.regionCode()))
                .filter(projection -> query.category() == null || query.category() == projection.category())
                .filter(projection -> !query.hasImage() || projection.thumbnailUrl() != null)
                .sorted(order())
                .toList();
        List<HanokListProjection> pageItems;
        boolean hasMore;
        if (week != null && !allFiltered.isEmpty()) {
            int size = allFiltered.size();
            int stride = Math.min(40, Math.max(1, size / 2));
            int start = Math.floorMod(week * stride, size);
            pageItems = java.util.stream.IntStream.range(0, Math.min(size, query.limit()))
                    .mapToObj(i -> allFiltered.get((start + i) % size)).toList();
            hasMore = false;
        } else {
            var limited = allFiltered.stream()
                    .filter(projection -> cursor == null || isAfterCursor(projection, cursor))
                    .limit(Math.max(query.limit(), 0) + 1L).toList();
            hasMore = limited.size() > query.limit();
            pageItems = hasMore ? limited.subList(0, query.limit()) : limited;
        }
        var cards = pageItems.stream()
                .map(projection -> new HanokCard(
                        projection.placeId(),
                        projection.name(),
                        projection.category(),
                        projection.regionName(),
                        projection.address(),
                        projection.coordinates(),
                        projection.thumbnailUrl(),
                        projection.summary(),
                        projection.tags(),
                        savedStateLookup.savedBy(query.memberId(), projection.placeId())))
                .toList();
        var nextCursor = hasMore ? encodeCursor(pageItems.getLast()) : null;
        return new HanokListPage(SCHEMA_VERSION, cards, allFiltered.size(), nextCursor, hasMore);
    }

    private Comparator<HanokListProjection> order() {
        return Comparator.comparing(HanokListProjection::publishedAt).reversed()
                .thenComparing(HanokListProjection::placeId);
    }

    private boolean matchesKeyword(HanokListProjection projection, String normalizedKeyword) {
        if (normalizedKeyword == null) {
            return true;
        }
        if (normalizedKeyword.equals(HanokListEligibility.KEYWORD)
                && HanokListEligibility.isHanokCategory(projection.category().name())) {
            return true;
        }
        return normalize(projection.name()).contains(normalizedKeyword)
                || normalize(projection.summary()).contains(normalizedKeyword)
                || projection.tags().stream()
                .map(this::normalize)
                .anyMatch(tag -> tag != null && tag.contains(normalizedKeyword));
    }

    private boolean isAfterCursor(HanokListProjection projection, DecodedCursor cursor) {
        int publishedComparison = projection.publishedAt().compareTo(cursor.publishedAt());
        if (publishedComparison < 0) {
            return true;
        }
        return publishedComparison == 0 && projection.placeId().compareTo(cursor.placeId()) > 0;
    }

    private String encodeCursor(HanokListProjection projection) {
        return CURSOR_PREFIX + projection.publishedAt() + "." + projection.placeId();
    }

    private DecodedCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        if (!cursor.startsWith(CURSOR_PREFIX)) {
            throw new HanokCursorInvalidException();
        }
        var payload = cursor.substring(CURSOR_PREFIX.length());
        var separator = payload.lastIndexOf('.');
        if (separator <= 0 || separator == payload.length() - 1) {
            throw new HanokCursorInvalidException();
        }
        try {
            var publishedAt = Instant.parse(payload.substring(0, separator));
            if (publishedAt.plus(CURSOR_TTL).isBefore(CURSOR_REFERENCE_NOW)) {
                throw new HanokCursorExpiredException();
            }
            return new DecodedCursor(publishedAt, payload.substring(separator + 1));
        } catch (HanokCursorExpiredException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new HanokCursorInvalidException();
        }
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    private record DecodedCursor(Instant publishedAt, String placeId) {
    }
}
