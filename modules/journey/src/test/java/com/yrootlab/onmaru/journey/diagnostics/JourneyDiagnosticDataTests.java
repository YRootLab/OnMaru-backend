package com.yrootlab.onmaru.journey.diagnostics;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
class JourneyDiagnosticDataTests {
    @Test void retainsOnlyClosedCodesAndNumbersRatherThanPrivateSummaryValues() {
        var summary = JourneyDiagnosticData.sanitize(Map.of("interpretationStatus","ALICE", "filledSlots",List.of("region","alice"),
                "candidateCounts",Map.of("alice",2), "llmUsed",true));
        assertThat(summary.toString()).doesNotContain("ALICE","alice").contains("OTHER","region");
    }
    @Test void rejectsFreeTextExtraFieldsAndNonFiniteLatency() {
        assertThatIllegalArgumentException().isThrownBy(() -> JourneyDiagnosticData.sanitize(Map.of("query","secret")));
        assertThatIllegalArgumentException().isThrownBy(() -> JourneyDiagnosticData.sanitize(Map.of("latenciesMs",Map.of("total",Double.NaN))));
        assertThat(JourneyDiagnosticData.sanitize(Map.of("candidateCounts",Map.of("name@example.com",1))).toString()).doesNotContain("name@example.com");
    }
}
