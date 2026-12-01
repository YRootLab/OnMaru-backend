package com.yrootlab.onmaru.persistence.operations.credit;

import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/** Same-connection coordinator for the durable admission-to-credit link. */
public final class JdbcJourneyCreditTransactionCoordinator implements JourneyCreditTransactionCoordinator {
    private final DataSource dataSource; private final Clock clock;
    public JdbcJourneyCreditTransactionCoordinator(DataSource dataSource, Clock clock){this.dataSource=dataSource;this.clock=clock;}
    @Override public AdmissionCreditReservation reserveAndLink(String memberId,String requestId,String idempotencyKey,UUID admissionReservationId){
        try(var c=dataSource.getConnection()){c.setAutoCommit(false); try {
            var result = reserveAndLinkOnConnection(c, memberId, requestId, idempotencyKey, admissionReservationId);
            c.commit(); return result;
        } catch(Exception e){ try{c.rollback();}catch(SQLException suppressed){e.addSuppressed(suppressed);} if(e instanceof RuntimeException x) throw x; throw new IllegalStateException("credit transaction failed",e); }
        } catch(SQLException e){ throw new IllegalStateException("credit transaction failed",e); }
    }
    @Override public AdmissionCreditReservation reserveAndLink(ConnectionScope scope,String memberId,String requestId,String idempotencyKey,UUID admissionReservationId){
        return scope.execute(c -> reserveAndLinkOnConnection(c, memberId, requestId, idempotencyKey, admissionReservationId));
    }
    @Override public AdmissionCreditReservation reserveAndLinkAndEnqueue(ConnectionScope scope, String memberId,
            String requestId, String idempotencyKey, UUID admissionReservationId, RunCreationPayload payload) {
        if (payload == null || payload.explorationId() == null || payload.actorKey() == null
                || payload.createdAt() == null || payload.deadlineAt() == null || payload.engine() == null
                || payload.requestHash() == null || payload.requestHash().length() > 128 || payload.generation() <= 0)
            throw new IllegalArgumentException("complete queue-intent payload required");
        return scope.execute(c -> {
            var reservation = reserveAndLinkOnConnection(c, memberId, requestId, idempotencyKey, admissionReservationId);
            try (var s = c.prepareStatement("""
                INSERT INTO onmaru.journey_queue_intents
                 (id,member_id,request_id,idempotency_key,monthly_ledger_id,state,attempt,exploration_id,actor_key,base_version,requested_created_at,requested_deadline_at,generation,engine,request_hash,created_at,updated_at)
                VALUES (?,?,?,?,?,'RESERVED',0,?,?,?,?,?,?,?,?,now(),now())
                ON CONFLICT (member_id,idempotency_key) DO NOTHING""")) {
                s.setObject(1, UUID.randomUUID()); s.setString(2, memberId); s.setString(3, requestId);
                s.setString(4, idempotencyKey); s.setObject(5, reservation.monthlyLedgerId());
                s.setObject(6, payload.explorationId()); s.setString(7, payload.actorKey()); s.setInt(8, payload.baseVersion());
                s.setObject(9, payload.createdAt().atOffset(java.time.ZoneOffset.UTC)); s.setObject(10, payload.deadlineAt().atOffset(java.time.ZoneOffset.UTC));
                s.setInt(11, payload.generation()); s.setString(12, payload.engine()); s.setString(13, payload.requestHash()); s.executeUpdate();
            } catch (java.sql.SQLException e) { throw new IllegalStateException("queue intent insert failed", e); }
            return reservation;
        });
    }
    private AdmissionCreditReservation reserveAndLinkOnConnection(java.sql.Connection c,String memberId,String requestId,String idempotencyKey,UUID admissionReservationId) {
        var period=MonthlyCreditLedger.period(clock);
        try{
            UUID ledger;
            try(var q=c.prepareStatement("SELECT id FROM onmaru.journey_ai_credit_ledger WHERE member_id=? AND idempotency_key=? FOR UPDATE")){q.setString(1,memberId);q.setString(2,idempotencyKey);try(var r=q.executeQuery()){if(r.next()){ledger=r.getObject(1,UUID.class);}else{ensurePeriod(c,memberId,period);ledger=UUID.randomUUID();try(var i=c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_ledger(id,member_id,period,request_id,idempotency_key,state,created_at,updated_at) VALUES(?,?,?,?,?,'RESERVED',now(),now())")){i.setObject(1,ledger);i.setString(2,memberId);i.setObject(3,period);i.setString(4,requestId);i.setString(5,idempotencyKey);i.executeUpdate();}try(var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_period SET reserved_count=reserved_count+1 WHERE member_id=? AND period=? AND charged_count+reserved_count<20")){u.setString(1,memberId);u.setObject(2,period);if(u.executeUpdate()!=1)throw new MonthlyCreditLedgerLimitException();}}}}
            try(var u=c.prepareStatement("UPDATE onmaru.operations_admission_reservations SET monthly_ledger_id=?,request_id=? WHERE id=? AND settled_at IS NULL")){u.setObject(1,ledger);u.setString(2,requestId);u.setObject(3,admissionReservationId);if(u.executeUpdate()!=1)throw new IllegalStateException("admission reservation unavailable");}
            return new AdmissionCreditReservation(admissionReservationId,ledger,memberId,requestId);
        }catch(Exception e){if(e instanceof RuntimeException x)throw x;throw new IllegalStateException("credit transaction failed",e);}
    }
    private void ensurePeriod(java.sql.Connection c,String m,LocalDate p)throws SQLException{try(var q=c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_period(member_id,period,charged_count,reserved_count) VALUES(?,?,0,0) ON CONFLICT DO NOTHING")){q.setString(1,m);q.setObject(2,p);q.executeUpdate();}}
    @Override public void release(AdmissionCreditReservation r){ transition(r,false); }
    @Override public void commit(AdmissionCreditReservation r,boolean assistantResponseReturned){ transition(r,assistantResponseReturned); }
    private void transition(AdmissionCreditReservation r, boolean charge) {
        try(var c=dataSource.getConnection()){c.setAutoCommit(false);try(var q=c.prepareStatement("SELECT state,period FROM onmaru.journey_ai_credit_ledger WHERE id=? FOR UPDATE")){q.setObject(1,r.monthlyLedgerId());try(var rows=q.executeQuery()){if(!rows.next())throw new IllegalArgumentException("unknown ledger");if(!"RESERVED".equals(rows.getString(1))){c.commit();return;}var p=rows.getObject(2,LocalDate.class);try(var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_ledger SET state=?,updated_at=now() WHERE id=? AND state='RESERVED'")){u.setString(1,charge?"CHARGED":"RELEASED");u.setObject(2,r.monthlyLedgerId());if(u.executeUpdate()!=1){c.commit();return;}}try(var u=c.prepareStatement("UPDATE onmaru.journey_ai_credit_period SET reserved_count=GREATEST(0,reserved_count-1),charged_count=charged_count+? WHERE member_id=? AND period=?")){u.setInt(1,charge?1:0);u.setString(2,r.memberId());u.setObject(3,p);u.executeUpdate();}c.commit();}}}catch(Exception e){try(var ignored=dataSource.getConnection()){}catch(Exception suppressed){e.addSuppressed(suppressed);}if(e instanceof RuntimeException x)throw x;throw new IllegalStateException("credit transition failed",e);}}
    public static final class MonthlyCreditLedgerLimitException extends RuntimeException {}
}
