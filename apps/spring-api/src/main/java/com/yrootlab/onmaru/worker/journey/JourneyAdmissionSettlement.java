package com.yrootlab.onmaru.worker.journey;

import com.yrootlab.onmaru.operations.admission.AdmissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

/** Replays durable terminal runs, including completion before reservation binding and failed notifications. */
public final class JourneyAdmissionSettlement {
    private static final Logger LOGGER = LoggerFactory.getLogger(JourneyAdmissionSettlement.class);
    private final DataSource dataSource;
    private final AdmissionService admission;

    public JourneyAdmissionSettlement(DataSource dataSource, AdmissionService admission) {
        this.dataSource = dataSource;
        this.admission = admission;
    }

    public static boolean refundable(String status, String outcome) {
        // A terminal assistant response is billable, including clarification and no-results.
        // Only runs that did not return an assistant response release the reservation.
        return !"COMPLETED".equals(status);
    }

    @Scheduled(fixedDelayString = "${onmaru.journey.run.sweep-delay-ms:1000}")
    public void reconcile() {
        try {
            var orphans = admission.refundExpiredReservations();
            if (orphans > 0) LOGGER.info("journey.ai orphan reservations refunded count={}", orphans);
        } catch (RuntimeException e) {
            LOGGER.warn("journey.ai orphan settlement failed; will retry", e);
        }
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement("""
                SELECT r.id, r.status::text, r.outcome, r.actor_key
                FROM onmaru.discovery_runs r
                JOIN onmaru.operations_admission_reservations a ON a.run_id = r.id
                WHERE a.settled_at IS NULL AND r.status IN ('COMPLETED', 'FAILED', 'CANCELLED')
                ORDER BY a.created_at LIMIT 100
                """); var rows = statement.executeQuery()) {
            while (rows.next()) {
                var id = rows.getObject("id", UUID.class);
                var refund = refundable(rows.getString("status"), rows.getString("outcome"));
                var subject = JourneyWorkerConfiguration.parseAdmissionSubject(rows.getString("actor_key"));
                var settled = subject == null ? admission.settleRun(id, refund)
                        : admission.settleRun(id, refund, new com.yrootlab.onmaru.operations.admission.AdmissionRequest("journey.ai", subject));
                if (settled) {
                    LOGGER.atInfo().addKeyValue("run.id", id).addKeyValue("refundRequested", refund)
                            .log("journey_ai_admission_settled");
                }
            }
        } catch (SQLException | RuntimeException exception) {
            LOGGER.warn("journey.ai admission settlement failed; pending reservations will be retried", exception);
        }
    }
}
