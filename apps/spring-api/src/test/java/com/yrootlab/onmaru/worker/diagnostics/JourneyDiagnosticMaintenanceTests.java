package com.yrootlab.onmaru.worker.diagnostics;
import com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class JourneyDiagnosticMaintenanceTests {
    @Test void statusOnlyMetricsNeverExposeUnexpectedIdentifiers() {
        var store=mock(JdbcJourneyDiagnosticStore.class);
        when(store.observeTerminal()).thenReturn(Map.of("COMPLETED",2,"private@example.com",1));
        var registry=new SimpleMeterRegistry();
        new JourneyDiagnosticConfiguration.JourneyDiagnosticMaintenance(store,Clock.systemUTC(),registry).observe();
        assertThat(registry.getMeters()).hasSize(1);
        var counter=registry.get("journey.turn.diagnostics.recorded").tag("status","COMPLETED").counter();
        assertThat(counter.count()).isEqualTo(2);
        assertThat(counter.getId().getTags()).allSatisfy(tag->assertThat(tag.getKey()).isEqualTo("status"));
    }
}
