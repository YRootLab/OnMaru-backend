package com.yrootlab.onmaru.persistence.operations.credit;

import com.yrootlab.onmaru.operations.credit.CreditProjection;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

/** Reads optional run-to-credit projection without changing the legacy snapshot JSON. */
public final class JdbcCreditProjectionReader {
    private final DataSource dataSource;
    public JdbcCreditProjectionReader(DataSource dataSource) { this.dataSource = dataSource; }
    public CreditProjection find(UUID runId) {
        try (var c=dataSource.getConnection(); var q=c.prepareStatement("""
                SELECT l.member_id,l.period,p.charged_count
                  FROM onmaru.operations_admission_reservations a
                  JOIN onmaru.journey_ai_credit_ledger l ON l.id=a.monthly_ledger_id
                  JOIN onmaru.journey_ai_credit_period p ON p.member_id=l.member_id AND p.period=l.period
                 WHERE a.run_id=? LIMIT 1
                """)) {
            q.setObject(1,runId); try(var r=q.executeQuery()){if(!r.next())return new CreditProjection(runId,null,null,null);var period=r.getObject(2,LocalDate.class);return new CreditProjection(runId,Math.max(0,20-r.getInt(3)),period,period.plusMonths(1));}
        } catch(SQLException e){throw new IllegalStateException("credit projection failure",e);}
    }
}
