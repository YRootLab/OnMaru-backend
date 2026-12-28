package com.yrootlab.onmaru.web.place.detail;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.catalog.application.query.detail.CoordinatesProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceDetailQueryService;
import com.yrootlab.onmaru.catalog.application.query.detail.RegionProjection;
import com.yrootlab.onmaru.persistence.catalog.TourApiPlaceReference;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiPage;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiParseResult;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiSourceRecord;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiUriBuilder;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TourApiFallbackPlaceDetailStoreTests {
    private final ObjectMapper json = new ObjectMapper();
    private final PlaceProjection base = PlaceProjection.publicPlace(
            "p-tourapi-126508", "기본 장소", "HISTORIC_SITE",
            new RegionProjection("kr-11", "서울"), "서울 종로구",
            new CoordinatesProjection(37.5, 127.0), List.of(), "DB 기본 설명", List.of(), null);
    private final TourApiUriBuilder uris = new TourApiUriBuilder(
            URI.create("https://example.test"), "test-key", "OnMaruTest");

    @Test
    void enrichesDatabaseBaseWhenTourApiSucceeds() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> false,
                (operation, uri) -> switch (operation) {
                    case "detailCommon2" -> page(operation, "{\"overview\":\"상세 설명\",\"firstimage\":\"https://image.test/a.jpg\"}");
                    case "detailIntro2" -> page(operation, "{\"usetime\":\"09:00~18:00\",\"parking\":\"가능\"}");
                    default -> page(operation, "{\"infoname\":\"안내\",\"infotext\":\"해설 제공\"}");
                }, uris);

        var result = store.findByPlaceId(base.placeId()).orElseThrow();

        assertThat(result.description()).isEqualTo("상세 설명");
        assertThat(result.images()).extracting("url").containsExactly("https://image.test/a.jpg");
        assertThat(result.highlights()).contains("09:00~18:00", "가능", "해설 제공");
    }

    @Test
    void returnsDatabaseBaseWhenTourApiFails() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> false,
                (operation, uri) -> { throw new java.io.IOException("provider unavailable"); }, uris);

        assertThat(store.findByPlaceId(base.placeId())).contains(base);
    }

    @Test
    void missingDatabasePlaceDoesNotCallTourApiAndRemainsNotFound() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.empty(), id -> { throw new AssertionError("reference lookup must not run"); }, id -> false,
                (operation, uri) -> { throw new AssertionError("TourAPI must not run"); }, uris);

        assertThat(store.findByPlaceId("missing")).isEmpty();
    }

    @Test
    void storedHanokDetailWinsWithoutCallingTourApi() {
        var stored = PlaceProjection.publicPlace(
                base.placeId(), base.name(), base.category(), base.region(), base.address(),
                base.coordinates(), List.of(new com.yrootlab.onmaru.catalog.application.query.detail.ImageProjection(
                        "https://catalog.test/cover.jpg", "기본 장소")), "충분한 소개 ".repeat(50), base.highlights(), null);
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(stored),
                id -> { throw new AssertionError("reference lookup must not run"); },
                id -> true,
                (operation, uri) -> { throw new AssertionError("TourAPI must not run"); }, uris);

        assertThat(store.findByPlaceId(base.placeId())).contains(stored);
    }

    @Test
    void enrichesShortOverviewEvenWhenStoredPhotoExists() {
        var stored = PlaceProjection.publicPlace(
                base.placeId(), base.name(), base.category(), base.region(), base.address(),
                base.coordinates(), List.of(new com.yrootlab.onmaru.catalog.application.query.detail.ImageProjection(
                        "https://catalog.test/cover.jpg", "기본 장소")), base.description(), base.highlights(), null);
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(stored),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> true,
                (operation, uri) -> switch (operation) {
                    case "detailCommon2" -> page(operation, "{\"overview\":\"골목 안쪽의 한옥 숙소 상세 소개\"}");
                    case "detailIntro2" -> page(operation, "{\"parking\":\"주차 불가\"}");
                    default -> page(operation, "{}");
                }, uris);

        var result = store.findByPlaceId(base.placeId()).orElseThrow();
        assertThat(result.description()).isEqualTo("골목 안쪽의 한옥 숙소 상세 소개");
        assertThat(result.highlights()).contains("주차 불가");
        assertThat(result.images()).extracting("url").contains("https://catalog.test/cover.jpg");
    }

    @Test
    void supplementsImageWhenStoredHanokDetailHasNoImage() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> true,
                (operation, uri) -> switch (operation) {
                    case "detailCommon2" -> page(operation, "{\"firstimage\":\"https://image.test/fallback.jpg\"}");
                    default -> page(operation, "{}");
                }, uris);

        assertThat(store.findByPlaceId(base.placeId()).orElseThrow().images())
                .extracting("url").containsExactly("https://image.test/fallback.jpg");
    }

    @Test
    void usesTourApiDetailImageWhenCommonHasNoPhoto() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> true,
                (operation, uri) -> switch (operation) {
                    case "detailImage2" -> {
                        assertThat(uri.toString()).contains("contentId=126508");
                        yield page(operation, "{\"originimgurl\":\"https://image.test/detail.jpg\"}");
                    }
                    default -> page(operation, "{}");
                }, uris);

        assertThat(store.findByPlaceId(base.placeId()).orElseThrow().images())
                .extracting("url").containsExactly("https://image.test/detail.jpg");
    }

    @Test
    void imageLookupContinuesWhenCommonDetailFails() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> true,
                (operation, uri) -> {
                    if ("detailCommon2".equals(operation)) throw new java.io.IOException("common unavailable");
                    return page(operation, "detailImage2".equals(operation)
                            ? "{\"originimgurl\":\"https://image.test/recovered.jpg\"}" : "{}");
                }, uris);

        assertThat(store.findByPlaceId(base.placeId()).orElseThrow().images())
                .extracting("url").containsExactly("https://image.test/recovered.jpg");
    }

    @Test
    void keepsCoverAndAddsDistinctDetailPhotos() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> true,
                (operation, uri) -> switch (operation) {
                    case "detailCommon2" -> page(operation, "{\"firstimage\":\"https://image.test/cover.jpg\"}");
                    case "detailImage2" -> TourApiParseResult.success(new TourApiPage(operation, 1, 2, 2, true,
                            List.of(
                                    new TourApiSourceRecord(operation, json.readTree("{\"originimgurl\":\"https://image.test/cover.jpg\"}")),
                                    new TourApiSourceRecord(operation, json.readTree("{\"originimgurl\":\"https://image.test/second.jpg\"}")))));
                    default -> page(operation, "{}");
                }, uris);

        assertThat(store.findByPlaceId(base.placeId()).orElseThrow().images())
                .extracting("url").containsExactly("https://image.test/cover.jpg", "https://image.test/second.jpg");
    }

    @Test
    void derivesTourApiContentIdWhenReferenceRowIsMissing() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.empty(),
                id -> true,
                (operation, uri) -> {
                    assertThat(operation).isIn("detailCommon2", "detailImage2");
                    assertThat(uri.toString()).contains("contentId=126508");
                    return page(operation, "detailCommon2".equals(operation)
                            ? "{\"firstimage\":\"https://image.test/derived.jpg\"}" : "{}");
                }, uris);

        assertThat(store.findByPlaceId(base.placeId()).orElseThrow().images())
                .extracting("url").containsExactly("https://image.test/derived.jpg");
    }

    @Test
    void hanokDetailKeepsSnapshotEligibilityWhenEnrichmentReplacesItsOverview() {
        var eligible = PlaceProjection.publicPlace(
                base.placeId(), base.name(), base.category(), base.region(), base.address(),
                base.coordinates(), base.images(), "전통 한옥을 둘러보는 마을", List.of(), null);
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(eligible),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> false,
                (operation, uri) -> page(operation, "{\"overview\":\"새로운 역사 문화 안내\"}"), uris);
        var service = new PlaceDetailQueryService(store, (memberId, placeId) -> false);

        assertThat(service.findHanok(base.placeId(), Optional.empty()))
                .hasValueSatisfying(detail -> {
                    assertThat(detail.category().name()).isEqualTo("HISTORIC_SITE");
                    assertThat(detail.description()).isEqualTo("새로운 역사 문화 안내");
                });
    }

    @Test
    void enrichmentCannotMakeAnUnrelatedSnapshotPlaceEligibleForHanokDetail() {
        var store = new TourApiFallbackPlaceDetailStore(
                id -> Optional.of(base),
                id -> Optional.of(new TourApiPlaceReference(id, "126508", "12")),
                id -> false,
                (operation, uri) -> page(operation, "{\"overview\":\"주변 한옥 관광 안내\"}"), uris);
        var service = new PlaceDetailQueryService(store, (memberId, placeId) -> false);

        assertThat(service.findHanok(base.placeId(), Optional.empty())).isEmpty();
        assertThat(service.findCanonicalPlace(base.placeId(), Optional.empty()))
                .hasValueSatisfying(detail ->
                        assertThat(detail.description()).isEqualTo("주변 한옥 관광 안내"));
    }

    private TourApiParseResult page(String operation, String body) throws Exception {
        return TourApiParseResult.success(new TourApiPage(operation, 1, 1, 1, true,
                List.of(new TourApiSourceRecord(operation, json.readTree(body)))));
    }
}
