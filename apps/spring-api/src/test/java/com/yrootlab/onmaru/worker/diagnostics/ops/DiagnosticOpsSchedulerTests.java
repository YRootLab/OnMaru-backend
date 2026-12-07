package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.yrootlab.onmaru.operations.diagnostics.*;
import com.yrootlab.onmaru.persistence.operations.diagnostics.JdbcDiagnosticOperationsStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.*;
import java.time.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
@ExtendWith(OutputCaptureExtension.class)
class DiagnosticOpsSchedulerTests {
    private final Instant now=Instant.parse("2026-11-30T16:00:00Z");
    private DiagnosticOpsProperties config(boolean enabled,DiagnosticOpsProperties.SinkMode mode){return new DiagnosticOpsProperties(true,enabled,"v1",1,.1,null,null,null,mode,"",Duration.ofSeconds(2),Duration.ofSeconds(5));}
    @Test void disabledSinkDoesNotClaimAndDeliveryFailureIsIsolatedWithoutPrivateLogs(CapturedOutput output) {
        var store=mock(JdbcDiagnosticOperationsStore.class);var sink=mock(DiagnosticAlertSink.class);
        new DiagnosticOpsScheduler(store,Clock.fixed(now,ZoneOffset.UTC),config(false,DiagnosticOpsProperties.SinkMode.LOCAL),sink).deliver();
        new DiagnosticOpsScheduler(store,Clock.fixed(now,ZoneOffset.UTC),config(true,DiagnosticOpsProperties.SinkMode.DISABLED),sink).deliver();verifyNoInteractions(store,sink);
        var alert=new DiagnosticAlertSink.Alert(UUID.randomUUID(),now.minusSeconds(3600),DiagnosticAlertPolicy.Rule.NON_ANSWER_PROXY_RATE,Map.of(),UUID.randomUUID(),1);
        when(store.claim(now)).thenReturn(Optional.of(alert),Optional.empty());doThrow(new IllegalStateException("private-user@example.com")).when(sink).deliver(alert);
        new DiagnosticOpsScheduler(store,Clock.fixed(now,ZoneOffset.UTC),config(true,DiagnosticOpsProperties.SinkMode.LOCAL),sink).deliver();
        verify(store).retry(alert,now);verify(store,never()).acknowledge(any(),any());assertThat(output.getAll()).contains("stage=delivery").doesNotContain("private-user",alert.alertId().toString());
    }
    @Test void hourlyScheduleRevisitsClosedHoursAndBothKstDaysAtMidnightBoundary() {
        var store=mock(JdbcDiagnosticOperationsStore.class);
        when(store.metrics(any(),any())).thenAnswer(i->new DiagnosticMetrics(i.getArgument(0),i.getArgument(1),0,0,0,0,0,0,0,0,0,0,0,0,0,0,null,null,null,Map.of()));
        new DiagnosticOpsScheduler(store,Clock.fixed(now,ZoneOffset.UTC),config(false,DiagnosticOpsProperties.SinkMode.DISABLED),null).aggregate();
        verify(store).metrics(Instant.parse("2026-11-30T13:00:00Z"),Instant.parse("2026-11-30T14:00:00Z"));
        verify(store,times(2)).metrics(Instant.parse("2026-11-30T14:00:00Z"),Instant.parse("2026-11-30T15:00:00Z"));
        verify(store).metrics(Instant.parse("2026-11-30T15:00:00Z"),now);
        verify(store).metrics(Instant.parse("2026-11-29T15:00:00Z"),Instant.parse("2026-11-30T15:00:00Z"));
        verify(store).metrics(Instant.parse("2026-11-30T15:00:00Z"),Instant.parse("2026-12-01T15:00:00Z"));
        verify(store,times(2)).capture(any(),eq("HOUR"),any(),any());verify(store,times(2)).capture(any(),eq("DAY"),isNull(),any());verify(store).cleanup(now);
    }

}
