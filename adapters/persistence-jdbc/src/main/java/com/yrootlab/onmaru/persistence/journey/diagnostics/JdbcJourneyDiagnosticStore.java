package com.yrootlab.onmaru.persistence.journey.diagnostics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.diagnostics.*;
import com.yrootlab.onmaru.journey.exploration.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public final class JdbcJourneyDiagnosticStore implements JourneyDiagnosticSink, JourneyDiagnosticQueryPort {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource source;
    public JdbcJourneyDiagnosticStore(DataSource source) { this.source=source; }

    @Override public void safeQuery(UUID runId,String safeQuery,Map<String,Object> versions) {
        if (safeQuery==null || safeQuery.codePointCount(0,safeQuery.length())>240 || safeQuery.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))
            throw new IllegalArgumentException("invalid safe query");
        try (var c=source.getConnection(); var s=c.prepareStatement("""
                UPDATE onmaru.journey_turn_diagnostics d SET masked_query=?,versions=?::jsonb
                WHERE run_id=? AND finalized_at IS NULL
                """)) {
            s.setString(1,safeQuery);s.setString(2,json(versions));s.setObject(3,runId);s.executeUpdate();
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public void summary(UUID runId,JourneyDiagnosticData data) {
        try(var c=source.getConnection()) { writeSummary(c,runId,data); }
        catch(SQLException e) { throw failure(e); }
    }
    /** Called by JdbcJourneyResultStore on its existing result transaction. */
    public static void writeSummary(Connection c,UUID runId,JourneyDiagnosticData data) throws SQLException {
        if(data==null) return;
        try(var s=c.prepareStatement("""
                UPDATE onmaru.journey_turn_diagnostics SET step_summary=?::jsonb,failure_code=?,
                    stage_latencies_ms=?::jsonb,versions=?::jsonb WHERE run_id=? AND finalized_at IS NULL
                """)) {
            s.setString(1,json(data.summary()));s.setString(2,data.failureCode());
            s.setString(3,json(data.summary().getOrDefault("latenciesMs",Map.of())));
            s.setString(4,json(data.versions()));s.setObject(5,runId);s.executeUpdate();
        }
    }
    @Override @SuppressWarnings("unchecked")
    public List<JourneyTurnDiagnostic> findByRunId(UUID runId) {
        try(var c=source.getConnection();var s=c.prepareStatement("SELECT * FROM onmaru.journey_turn_diagnostics WHERE run_id=? ORDER BY turn_id")) {
            s.setObject(1,runId);
            try(var rows=s.executeQuery()) {
                var out=new ArrayList<JourneyTurnDiagnostic>();
                while(rows.next()) out.add(new JourneyTurnDiagnostic(rows.getObject("turn_id",UUID.class),runId,
                        rows.getString("masked_query"),JSON.readValue(rows.getString("step_summary"),Map.class),rows.getString("failure_code"),
                        JSON.readValue(rows.getString("stage_latencies_ms"),Map.class),JSON.readValue(rows.getString("versions"),Map.class),rows.getString("status")));
                return List.copyOf(out);
            }
        } catch(Exception e){throw new IllegalStateException("journey diagnostic query failed",e);}
    }

    public void assertCanReact(UUID explorationId,UUID clientTurnId,ExplorationActor actor,Instant now) {
        try(var c=source.getConnection()){ownedTurn(c,explorationId,clientTurnId,actor,now);}
        catch(SQLException e){throw failure(e);}
    }
    private static UUID ownedTurn(Connection c,UUID explorationId,UUID clientTurnId,ExplorationActor actor,Instant now) throws SQLException {
        String owner=actor.type()==ExplorationActorType.MEMBER?"owner_member_id":"owner_guest_id";
        try(var s=c.prepareStatement("""
                SELECT t.id FROM onmaru.discovery_turns t
                JOIN onmaru.discovery_explorations e ON e.id=t.exploration_id
                LEFT JOIN onmaru.identity_members m ON m.id=e.owner_member_id
                WHERE e.id=? AND t.client_turn_id=? AND e.%s=? AND e.deleted_at IS NULL
                  AND (e.expires_at IS NULL OR e.expires_at>?)
                  AND (e.owner_member_id IS NULL OR m.status='ACTIVE')
                """.formatted(owner))) {
            s.setObject(1,explorationId);s.setObject(2,clientTurnId);s.setObject(3,UUID.fromString(actor.subject()));s.setTimestamp(4,Timestamp.from(now));
            try(var r=s.executeQuery()){if(!r.next())throw new ExplorationNotFoundException();return r.getObject(1,UUID.class);}
        }
    }

    public void react(UUID explorationId,UUID clientTurnId,ExplorationActor actor,UUID eventId,JourneyReactionType type,Instant now) {
        try(var c=source.getConnection()) {
            c.setAutoCommit(false);
            try {
                lock(c,explorationId);
                UUID turn=ownedTurn(c,explorationId,clientTurnId,actor,now);
                try(var s=c.prepareStatement("""
                        INSERT INTO onmaru.journey_turn_reactions(turn_id,event_id,event_type,created_at) VALUES(?,?,?,?)
                        ON CONFLICT(turn_id,event_id) DO NOTHING
                        """)) {
                    s.setObject(1,turn);s.setObject(2,eventId);s.setString(3,type.name());s.setTimestamp(4,Timestamp.from(now));s.executeUpdate();
                }
                try(var s=c.prepareStatement("SELECT event_type FROM onmaru.journey_turn_reactions WHERE turn_id=? AND event_id=?")) {
                    s.setObject(1,turn);s.setObject(2,eventId);
                    try(var r=s.executeQuery()) { if(!r.next() || !r.getString(1).equals(type.name())) throw new ExplorationInputInvalidException("eventId"); }
                }
                c.commit();
            } catch(RuntimeException|SQLException e) { c.rollback();throw e; }
        } catch(SQLException e) { throw failure(e); }
    }
    public int cleanup(Instant now) {
        try(var c=source.getConnection()) {
            c.setAutoCommit(false);
            try {
                int count=0;
                for(String table:List.of("journey_turn_reactions","journey_turn_diagnostics")) {
                    try(var s=c.prepareStatement("DELETE FROM onmaru."+table+" WHERE ctid IN (SELECT ctid FROM onmaru."+table+
                            " WHERE created_at < ? ORDER BY created_at LIMIT 1000 FOR UPDATE SKIP LOCKED)")) {
                        s.setTimestamp(1,Timestamp.from(now.minus(java.time.Duration.ofDays(90))));count+=s.executeUpdate();
                    }
                }
                c.commit();return count;
            } catch(RuntimeException|SQLException e) {c.rollback();throw e;}
        } catch(SQLException e) {throw failure(e);}
    }
    public Map<String,Integer> observeTerminal() {
        try(var c=source.getConnection();var s=c.prepareStatement("""
                WITH pending AS (SELECT turn_id FROM onmaru.journey_turn_diagnostics
                    WHERE finalized_at IS NOT NULL AND observed_at IS NULL ORDER BY finalized_at LIMIT 1000 FOR UPDATE SKIP LOCKED),
                observed AS (UPDATE onmaru.journey_turn_diagnostics d SET observed_at=clock_timestamp()
                    FROM pending p WHERE p.turn_id=d.turn_id RETURNING d.status)
                SELECT status,count(*) AS total FROM observed GROUP BY status
                """); var rows=s.executeQuery()) {
            var out=new HashMap<String,Integer>();while(rows.next()) out.put(rows.getString(1),rows.getInt(2));return out;
        } catch(SQLException e){throw failure(e);}
    }
    private static void lock(Connection c,UUID id) throws SQLException {
        try(var s=c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?::text,892))")){s.setString(1,id.toString());s.execute();}
    }
    private static String json(Object value) {try{return JSON.writeValueAsString(value);}catch(Exception e){throw new IllegalArgumentException("invalid diagnostic data");}}
    private static IllegalStateException failure(SQLException e){return new IllegalStateException("journey diagnostic persistence failed",e);}
}
