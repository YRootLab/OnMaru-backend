package com.yrootlab.onmaru.web.place.detail;

import com.yrootlab.onmaru.catalog.application.query.detail.ImageProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceDetailStore;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceProjection;
import com.yrootlab.onmaru.persistence.catalog.JdbcPlaceDetailStore;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiHttpClient;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiParseResult;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiUriBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

final class TourApiFallbackPlaceDetailStore implements PlaceDetailStore {
    private final PlaceDetailStore database;
    private final Function<String, Optional<com.yrootlab.onmaru.persistence.catalog.TourApiPlaceReference>> references;
    private final DetailFetcher fetcher;
    private final java.util.function.Predicate<String> storedHanokDetail;
    private final TourApiUriBuilder uris;
    private final ConcurrentHashMap<String, CachedProjection> detailCache = new ConcurrentHashMap<>();
    private static final long CACHE_NANOS = java.util.concurrent.TimeUnit.MINUTES.toNanos(10);
    private record CachedProjection(PlaceProjection value, long expiresAt) {}

    TourApiFallbackPlaceDetailStore(JdbcPlaceDetailStore database, TourApiHttpClient client, TourApiUriBuilder uris) {
        this(database, database::findTourApiReference, database::hasStoredHanokDetail, client::get, uris);
    }

    TourApiFallbackPlaceDetailStore(
            PlaceDetailStore database,
            Function<String, Optional<com.yrootlab.onmaru.persistence.catalog.TourApiPlaceReference>> references,
            java.util.function.Predicate<String> storedHanokDetail,
            DetailFetcher fetcher,
            TourApiUriBuilder uris) {
        this.database = database;
        this.references = references;
        this.storedHanokDetail = storedHanokDetail;
        this.fetcher = fetcher;
        this.uris = uris;
    }

    @Override public Optional<PlaceProjection> findByPlaceId(String placeId) {
        return enrich(placeId, database.findByPlaceId(placeId));
    }

    @Override public Optional<PlaceProjection> findHanokByPlaceId(String placeId) {
        return enrich(placeId, database.findHanokByPlaceId(placeId));
    }

    private Optional<PlaceProjection> enrich(String placeId, Optional<PlaceProjection> found) {
        if (found.isEmpty()) return found;
        // Hanok detail snapshot이 있어도 이미지가 비어 있을 수 있다. 이 경우에는
        // TourAPI의 firstimage를 보충해야 여정 카드가 임시 이미지로 빠지지 않는다.
        if (storedHanokDetail.test(placeId) && found.get().images() != null && !found.get().images().isEmpty()
                && found.get().description() != null && found.get().description().length() >= 280) return found;
        CachedProjection cached = detailCache.get(placeId);
        if (cached != null && System.nanoTime() < cached.expiresAt()) return Optional.of(cached.value());
        try {
            var reference = references.apply(placeId).orElse(null);
            String contentId = reference != null ? reference.contentId() : embeddedTourApiContentId(placeId);
            if (contentId == null) return found;
            var base = found.orElseThrow();
            var common = fetchOptional("detailCommon2", uris.detailCommon(contentId));
            var intro = reference == null || reference.contentTypeId() == null
                    ? null : fetchOptional("detailIntro2", uris.detailIntro(contentId, reference.contentTypeId()));
            var info = reference == null || reference.contentTypeId() == null
                    ? null : fetchOptional("detailInfo2", uris.detailInfo(contentId, reference.contentTypeId()));
            String description = text(common, "overview", base.description());
            String image = firstNonBlank(text(common, "firstimage", null), text(common, "firstimage2", null));
            var images = new ArrayList<ImageProjection>();
            if (image != null) images.add(new ImageProjection(image, base.name()));
            else if (base.images() != null) images.addAll(base.images());
            var detailImages = images.size() >= 5 ? null : fetchOptional("detailImage2", uris.detailImage(contentId));
            if (detailImages != null && detailImages.page() != null) {
                detailImages.page().items().stream()
                            .map(item -> item.fields().path("originimgurl").asText(""))
                            .filter(url -> url.startsWith("https://") || url.startsWith("http://"))
                            .distinct().limit(5)
                            .map(url -> new ImageProjection(url, base.name()))
                            .filter(detail -> images.stream().noneMatch(existing -> existing.url().equals(detail.url())))
                            .limit(Math.max(0, 5 - images.size()))
                            .forEach(images::add);
            }
            var highlights = new ArrayList<>(base.highlights());
            for (String field : List.of("usetime", "restdate", "parking", "expguide", "reservation")) {
                String value = text(intro, field, null); if (value != null) highlights.add(value);
            }
            if (info != null && info.page() != null) info.page().items().forEach(item -> {
                String value = item.fields().path("infotext").asText(""); if (!value.isBlank()) highlights.add(value);
            });
            var enriched = new PlaceProjection(base.placeId(), base.name(), base.category(), base.region(),
                    base.address(), base.coordinates(), List.copyOf(images), description, List.copyOf(highlights),
                    base.contentTags(), base.odiiLinkedResourceId(), base.status(), base.ambiguousMapping());
            if (common != null || intro != null || info != null || detailImages != null) {
                if (detailCache.size() >= 500) detailCache.clear();
                detailCache.put(placeId, new CachedProjection(enriched, System.nanoTime() + CACHE_NANOS));
            }
            return Optional.of(enriched);
        } catch (Exception ignored) {
            return found;
        }
    }

    private TourApiParseResult fetch(String operation, java.net.URI uri) throws Exception { return fetcher.fetch(operation, uri); }

    private TourApiParseResult fetchOptional(String operation, java.net.URI uri) {
        try {
            return fetch(operation, uri);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // An unavailable detail operation must not discard other verified fields.
        }
        return null;
    }

    private String embeddedTourApiContentId(String placeId) {
        if (placeId == null || !placeId.startsWith("p-tourapi-")) return null;
        String contentId = placeId.substring("p-tourapi-".length());
        return contentId.matches("\\d+") ? contentId : null;
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
    private String text(TourApiParseResult result, String field, String fallback) {
        if (result == null || result.page() == null || result.page().items().isEmpty()) return fallback;
        String value = result.page().items().getFirst().fields().path(field).asText("");
        return value.isBlank() ? fallback : value;
    }

    @FunctionalInterface
    interface DetailFetcher {
        TourApiParseResult fetch(String operation, java.net.URI uri) throws Exception;
    }
}
