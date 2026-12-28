package com.yrootlab.onmaru.tourism.catalog.mapping;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.catalog.application.qualification.CanonicalCategory;
import com.yrootlab.onmaru.catalog.application.qualification.SourceQualificationPolicy;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiSourceRecord;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TourApiCatalogSourceMapperTests {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TourApiCatalogSourceMapper mapper = new TourApiCatalogSourceMapper();
    private final SourceQualificationPolicy policy = SourceQualificationPolicy.withDefaultAllowlist();

    @Test
    void mapsTourApiItemFieldsIntoQualificationSourceRecord() {
        TourApiSourceRecord item = new TourApiSourceRecord("areaBasedList2", objectMapper.createObjectNode()
                .put("contentid", "2944595")
                .put("contenttypeid", "39")
                .put("title", "한옥 카페")
                .put("cat1", "A05")
                .put("cat2", "A0502")
                .put("cat3", "A05020900")
                .put("mapx", "127.148000")
                .put("mapy", "35.815000")
                .put("serviceKey", "MUST_NOT_SURFACE"));

        var result = policy.qualify(mapper.toSourceRecord(item));

        assertThat(result.candidate()).isPresent();
        assertThat(result.candidate().orElseThrow().category()).isEqualTo(CanonicalCategory.HANOK_CAFE);
    }

    @Test
    void legacyCafeCodeDoesNotMakeAnOrdinaryBakeryAHanokCafe() {
        var item = new TourApiSourceRecord("areaBasedList2", objectMapper.createObjectNode()
                .put("contentid", "1796079").put("title", "성심당")
                .put("contenttypeid", "39").put("cat1", "A05")
                .put("cat2", "A0502").put("cat3", "A05020900")
                .put("mapx", "127.427").put("mapy", "36.327"));
        assertThat(policy.qualify(mapper.toSourceRecord(item)).candidate().orElseThrow().category())
                .isEqualTo(CanonicalCategory.CAFE);
    }

    @Test
    void invalidCoordinateDiagnosticFromMappedItemDoesNotExposeSecretFields() {
        TourApiSourceRecord item = new TourApiSourceRecord("areaBasedList2", objectMapper.createObjectNode()
                .put("contentid", "900001")
                .put("contenttypeid", "12")
                .put("title", "좌표가 손상된 한옥")
                .put("cat1", "A02")
                .put("cat2", "A0201")
                .put("cat3", "A02010700")
                .put("mapx", "invalid")
                .put("mapy", "37.5")
                .put("token", "MUST_NOT_SURFACE"));

        var result = policy.qualify(mapper.toSourceRecord(item));

        assertThat(result.quarantine()).isPresent();
        assertThat(result.quarantine().orElseThrow().redactedPayload().toString())
                .doesNotContain("MUST_NOT_SURFACE")
                .contains("<REDACTED>");
    }
}
