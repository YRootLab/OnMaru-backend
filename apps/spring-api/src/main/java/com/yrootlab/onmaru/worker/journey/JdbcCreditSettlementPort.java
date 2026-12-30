package com.yrootlab.onmaru.worker.journey;

import com.yrootlab.onmaru.journey.worker.CreditSettlementPort;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerRequest;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.util.UUID;

/**
 * Spring adapter; worker only sees the journey port. The worker request carries a per-poll request id, so the
 * monthly ledger entry is found through the run's admission reservation (run_id -> monthly_ledger_id).
 */
public final class JdbcCreditSettlementPort implements CreditSettlementPort {
    private static final Logger log = LoggerFactory.getLogger(JdbcCreditSettlementPort.class);
    private static final String LEDGER_BY_RUN = """
            SELECT monthly_ledger_id FROM onmaru.operations_admission_reservations
            WHERE run_id = ? AND monthly_ledger_id IS NOT NULL
            LIMIT 1
            """;

    private final MonthlyCreditLedger ledger;
    private final DataSource dataSource;

    public JdbcCreditSettlementPort(MonthlyCreditLedger ledger, DataSource dataSource) {
        this(ledger, dataSource, ignored -> false);
    }

    private final java.util.function.Predicate<String> testers;

    JdbcCreditSettlementPort(MonthlyCreditLedger ledger, DataSource dataSource, java.util.function.Predicate<String> testers) {
        this.testers = testers;
        this.ledger = ledger;
        this.dataSource = dataSource;
    }

    @Override
    public void settle(JourneyWorkerRequest request, String outcome, boolean assistantResponseReturned) {
        try {
            String key = request.actorKey();
            if (assistantResponseReturned && key != null && key.startsWith("MEMBER:") && testers.test(key.substring(7))) {
                assistantResponseReturned = false;
            }
            UUID ledgerId = ledgerIdForRun(request.runId());
            if (ledgerId != null) {
                ledger.settle(ledgerId, assistantResponseReturned);
                return;
            }
            var actor = request.actorKey();
            if (actor == null || request.requestId() == null) return;
            int colon = actor.indexOf(':');
            if (colon > 0 && !"MEMBER".equalsIgnoreCase(actor.substring(0, colon))) return;
            ledger.settleByRequest(colon > 0 ? actor.substring(colon + 1) : actor, request.requestId(), assistantResponseReturned);
        } catch (RuntimeException exception) {
            // Settlement must never fail an already-finished run.
            log.warn("journey credit settlement skipped: {}", exception.getMessage());
        }
    }

    private UUID ledgerIdForRun(UUID runId) {
        if (runId == null || dataSource == null) return null;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(LEDGER_BY_RUN)) {
            statement.setObject(1, runId);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? rows.getObject(1, UUID.class) : null;
            }
        } catch (java.sql.SQLException exception) {
            throw new IllegalStateException("credit ledger lookup failed", exception);
        }
    }
}
