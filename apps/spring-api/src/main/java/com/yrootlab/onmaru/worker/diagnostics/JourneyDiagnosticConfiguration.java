package com.yrootlab.onmaru.worker.diagnostics;

import com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.ObjectProvider;
import javax.sql.DataSource;
import java.time.Clock;
import java.util.Set;
import org.slf4j.*;

@Configuration
public class JourneyDiagnosticConfiguration {
    @Bean @ConditionalOnBean(DataSource.class)
    JdbcJourneyDiagnosticStore journeyDiagnosticStore(DataSource source) {return new JdbcJourneyDiagnosticStore(source);}
    @Bean @ConditionalOnBean(DataSource.class)
    JourneyDiagnosticMaintenance journeyDiagnosticMaintenance(JdbcJourneyDiagnosticStore store,Clock clock,ObjectProvider<MeterRegistry> registry) {
        return new JourneyDiagnosticMaintenance(store,clock,registry.getIfAvailable());
    }
    public static final class JourneyDiagnosticMaintenance {
        private static final Logger LOG=LoggerFactory.getLogger(JourneyDiagnosticMaintenance.class);
        private final JdbcJourneyDiagnosticStore store;private final Clock clock;private final MeterRegistry metrics;
        JourneyDiagnosticMaintenance(JdbcJourneyDiagnosticStore store,Clock clock,MeterRegistry metrics){this.store=store;this.clock=clock;this.metrics=metrics;}
        @Scheduled(fixedDelayString="${onmaru.journey.diagnostics.observe-delay-ms:5000}")
        public void observe() {
            try {
                store.observeTerminal().forEach((status,count)-> {
                    if(!Set.of("COMPLETED","FAILED","CANCELLED").contains(status)) return;
                    if(metrics!=null) metrics.counter("journey.turn.diagnostics.recorded","status",status).increment(count);
                    LOG.atInfo().addKeyValue("status",status).addKeyValue("count",count).log("journey_turn_diagnostics");
                });
            }catch(RuntimeException e){LOG.warn("journey_turn_diagnostics observation failed",e);}
        }
        @Scheduled(fixedDelayString="${onmaru.journey.diagnostics.cleanup-delay-ms:3600000}")
        public void cleanup(){try{store.cleanup(clock.instant());}catch(RuntimeException e){LOG.warn("journey_turn_diagnostics retention failed",e);}}
    }
}
