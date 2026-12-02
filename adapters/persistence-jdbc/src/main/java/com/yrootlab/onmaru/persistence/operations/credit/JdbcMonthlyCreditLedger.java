package com.yrootlab.onmaru.persistence.operations.credit;

import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/** PostgreSQL adapter; row locks make reserve/settle atomic across workers. */
public final class JdbcMonthlyCreditLedger implements MonthlyCreditLedger {
    private final DataSource dataSource;
    private final Clock clock;
    public JdbcMonthlyCreditLedger(DataSource dataSource, Clock clock) { this.dataSource = dataSource; this.clock = clock; }

    /** Connection-aware reserve core. Caller owns transaction boundaries. */
    public Reservation reserve(java.sql.Connection c, String memberId, String requestId, String idempotencyKey) throws SQLException {
        var period = MonthlyCreditLedger.period(clock);
        try (var q = c.prepareStatement("SELECT id FROM onmaru.journey_ai_credit_ledger WHERE member_id=? AND idempotency_key=? AND period=? FOR UPDATE")) {
            q.setString(1, memberId); q.setString(2, idempotencyKey); q.setObject(3, period);
            try (var r = q.executeQuery()) {
                if (r.next()) return new Reservation(r.getObject(1, UUID.class), memberId, period, remaining(c, memberId, period), true);
            }
        }
        ensurePeriod(c, memberId, period);
        int used;
        try (var q = c.prepareStatement("SELECT charged_count,reserved_count FROM onmaru.journey_ai_credit_period WHERE member_id=? AND period=? FOR UPDATE")) {
            q.setString(1, memberId); q.setObject(2, period);
            try (var r = q.executeQuery()) { r.next(); used = r.getInt(1) + r.getInt(2); }
        }
        if (used >= MONTHLY_LIMIT) throw new CreditLimitExceededException();
        var id = UUID.randomUUID();
        try (var u = c.prepareStatement("UPDATE onmaru.journey_ai_credit_period SET reserved_count=reserved_count+1 WHERE member_id=? AND period=?")) {
            u.setString(1, memberId); u.setObject(2, period); u.executeUpdate();
        }
        try (var i = c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_ledger(id,member_id,period,request_id,idempotency_key,state,created_at,updated_at) VALUES (?,?,?,?,?,'RESERVED',now(),now())")) {
            i.setObject(1, id); i.setString(2, memberId); i.setObject(3, period); i.setString(4, requestId); i.setString(5, idempotencyKey); i.executeUpdate();
        }
        return new Reservation(id, memberId, period, MONTHLY_LIMIT - used - 1, false);
    }

    @Override public Reservation reserve(String memberId, String requestId, String idempotencyKey) {
        var period = MonthlyCreditLedger.period(clock);
        try (var c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (var q = c.prepareStatement("SELECT id,state FROM onmaru.journey_ai_credit_ledger WHERE member_id=? AND idempotency_key=? AND period=? FOR UPDATE")) {
                    q.setString(1, memberId); q.setString(2, idempotencyKey); q.setObject(3, period);
                    try (var r=q.executeQuery()) { if (r.next()) { var id=r.getObject(1,UUID.class); c.commit(); return new Reservation(id,memberId,period,remaining(c,memberId,period),true); } }
                }
                ensurePeriod(c,memberId,period);
                int used; try (var q=c.prepareStatement("SELECT charged_count,reserved_count FROM onmaru.journey_ai_credit_period WHERE member_id=? AND period=? FOR UPDATE")){q.setString(1,memberId);q.setObject(2,period);try(var r=q.executeQuery()){r.next();used=r.getInt(1)+r.getInt(2);}}
                if (used >= MONTHLY_LIMIT) throw new CreditLimitExceededException();
                var id=UUID.randomUUID();
                try (var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_period SET reserved_count=reserved_count+1 WHERE member_id=? AND period=?")){u.setString(1,memberId);u.setObject(2,period);u.executeUpdate();}
                try (var i=c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_ledger(id,member_id,period,request_id,idempotency_key,state,created_at,updated_at) VALUES (?,?,?,?,?,'RESERVED',now(),now())")){i.setObject(1,id);i.setString(2,memberId);i.setObject(3,period);i.setString(4,requestId);i.setString(5,idempotencyKey);i.executeUpdate();}
                c.commit(); return new Reservation(id,memberId,period,MONTHLY_LIMIT-used-1,false);
            } catch (Exception e) { c.rollback(); if(e instanceof RuntimeException x) throw x; throw new IllegalStateException("credit ledger failure",e); }
        } catch(SQLException e){throw new IllegalStateException("credit ledger failure",e);}
    }
    @Override public Settlement settle(UUID id, boolean assistantResponseReturned) {
        try(var c=dataSource.getConnection()){c.setAutoCommit(false);try(var q=c.prepareStatement("SELECT member_id,period,state FROM onmaru.journey_ai_credit_ledger WHERE id=? FOR UPDATE")){q.setObject(1,id);try(var r=q.executeQuery()){if(!r.next())throw new IllegalArgumentException("unknown reservation");var m=r.getString(1);var p=r.getObject(2,LocalDate.class);if("RESERVED".equals(r.getString(3))){try(var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_ledger SET state=?,updated_at=now() WHERE id=?")){u.setString(1,assistantResponseReturned?"CHARGED":"RELEASED");u.setObject(2,id);u.executeUpdate();}try(var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_period SET reserved_count=reserved_count-1,charged_count=charged_count+? WHERE member_id=? AND period=?")){u.setInt(1,assistantResponseReturned?1:0);u.setString(2,m);u.setObject(3,p);u.executeUpdate();}}var rem=remaining(c,m,MonthlyCreditLedger.period(clock));c.commit();return new Settlement(id,assistantResponseReturned,rem);}}}catch(SQLException e){throw new IllegalStateException("credit settlement failure",e);}}
    @Override public Balance balance(String memberId){var p=MonthlyCreditLedger.period(clock);try(var c=dataSource.getConnection()){return new Balance(memberId,p,remaining(c,memberId,p),p.plusMonths(1));}catch(SQLException e){throw new IllegalStateException("credit balance failure",e);}}
    private int remaining(java.sql.Connection c,String m,LocalDate p)throws SQLException{ensurePeriod(c,m,p);try(var q=c.prepareStatement("SELECT charged_count FROM onmaru.journey_ai_credit_period WHERE member_id=? AND period=?")){q.setString(1,m);q.setObject(2,p);try(var r=q.executeQuery()){r.next();return Math.max(0,MONTHLY_LIMIT-r.getInt(1));}}}
    private void ensurePeriod(java.sql.Connection c,String m,LocalDate p)throws SQLException{try(var q=c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_period(member_id,period,charged_count,reserved_count) VALUES(?,?,0,0) ON CONFLICT DO NOTHING")){q.setString(1,m);q.setObject(2,p);q.executeUpdate();}}
    @Override public Settlement settleByRequest(String memberId, String requestId, boolean assistantResponseReturned) {
        try (var c=dataSource.getConnection(); var q=c.prepareStatement("SELECT id FROM onmaru.journey_ai_credit_ledger WHERE member_id=? AND request_id=? ORDER BY created_at DESC LIMIT 1")) {
            q.setString(1,memberId); q.setString(2,requestId); try(var r=q.executeQuery()){ if(!r.next()) throw new IllegalArgumentException("unknown credit request"); return settle(r.getObject(1,UUID.class),assistantResponseReturned); }
        } catch(SQLException e){ throw new IllegalStateException("credit request lookup failure",e); }
    }
    public static final class CreditLimitExceededException extends RuntimeException {}
}
