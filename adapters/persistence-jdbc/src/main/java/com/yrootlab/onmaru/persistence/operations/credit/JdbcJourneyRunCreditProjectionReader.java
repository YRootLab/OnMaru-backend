package com.yrootlab.onmaru.persistence.operations.credit;

import com.yrootlab.onmaru.operations.credit.CreditProjection;
import com.yrootlab.onmaru.operations.credit.JourneyRunCreditProjectionReader;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public final class JdbcJourneyRunCreditProjectionReader implements JourneyRunCreditProjectionReader {
    private final DataSource dataSource;
    public JdbcJourneyRunCreditProjectionReader(DataSource dataSource) { this.dataSource = dataSource; }
    @Override public Optional<CreditProjection> findByRunId(UUID runId) {
        try (var c = dataSource.getConnection();
             var s = c.prepareStatement("""
                 SELECT q.monthly_ledger_id,p.period,
                        20-p.charged_count AS remaining_monthly_credits
                   FROM onmaru.journey_queue_intents q
                   JOIN onmaru.journey_ai_credit_period p
                     ON p.member_id=q.member_id AND p.period=(SELECT period FROM onmaru.journey_ai_credit_ledger WHERE id=q.monthly_ledger_id)
                  WHERE q.run_id=? AND q.monthly_ledger_id IS NOT NULL
                 """)) {
            s.setObject(1, runId);
            try (var r = s.executeQuery()) {
                if (!r.next()) return Optional.empty();
                LocalDate period = r.getObject("period", LocalDate.class);
                return Optional.of(new CreditProjection(runId, r.getInt("remaining_monthly_credits"), period, period.plusMonths(1)));
            }
        } catch (SQLException e) { throw new IllegalStateException("credit projection lookup failed", e); }
    }
}
