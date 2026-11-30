package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.yrootlab.onmaru.operations.diagnostics.*;
import com.yrootlab.onmaru.persistence.operations.diagnostics.JdbcDiagnosticOperationsStore;
import org.springframework.scheduling.annotation.Scheduled;
import org.slf4j.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;

public final class DiagnosticOpsScheduler {
    private static final Logger LOG=LoggerFactory.getLogger(DiagnosticOpsScheduler.class);
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private final JdbcDiagnosticOperationsStore store;
    private final Clock clock;
    private final DiagnosticOpsProperties config;
    private final DiagnosticAlertSink sink;
    public DiagnosticOpsScheduler(JdbcDiagnosticOperationsStore store,Clock clock,DiagnosticOpsProperties config,DiagnosticAlertSink sink) {
        this.store=store;this.clock=clock;this.config=config;this.sink=sink;config.policy();
    }
    @Scheduled(fixedDelayString="${onmaru.journey.diagnostics.ops.aggregate-delay-ms:3600000}",initialDelayString="${onmaru.journey.diagnostics.ops.aggregate-initial-delay-ms:60000}")
    public void aggregate() {
        if(!config.aggregationEnabled())return;
        try {
            var end=clock.instant().truncatedTo(ChronoUnit.HOURS);var days=new HashSet<LocalDate>();
            // Revisit two closed cohorts: the preceding hour may have ended with a running last turn.
            for(int i=2;i>=1;i--) {
                var start=end.minus(i,ChronoUnit.HOURS);
                var current=store.metrics(start,start.plus(1,ChronoUnit.HOURS));
                var previous=store.metrics(start.minus(1,ChronoUnit.HOURS),start);
                store.capture(current,"HOUR",previous,config.policy());days.add(start.atZone(KST).toLocalDate());
            }
            for(var day:days){var start=day.atStartOfDay(KST).toInstant();store.capture(store.metrics(start,day.plusDays(1).atStartOfDay(KST).toInstant()),"DAY",null,config.policy());}
            store.cleanup(clock.instant());
        }catch(RuntimeException failure){LOG.warn("journey_diagnostic_ops failed stage=aggregate");}
    }
    @Scheduled(fixedDelayString="${onmaru.journey.diagnostics.ops.delivery-delay-ms:5000}",initialDelayString="${onmaru.journey.diagnostics.ops.delivery-initial-delay-ms:60000}")
    public void deliver() {
        if(!config.alertsEnabled() || config.sinkMode()==DiagnosticOpsProperties.SinkMode.DISABLED || sink==null)return;
        try {
            for(int i=0;i<20;i++) {
                var next=store.claim(clock.instant());if(next.isEmpty())return;var alert=next.get();
                try {sink.deliver(alert);store.acknowledge(alert,clock.instant());}
                catch(RuntimeException failure){LOG.warn("journey_diagnostic_ops failed stage=delivery");store.retry(alert,clock.instant());}
            }
        }catch(RuntimeException failure){LOG.warn("journey_diagnostic_ops failed stage=outbox");}
    }
}
