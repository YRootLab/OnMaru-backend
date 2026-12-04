package com.yrootlab.onmaru.persistence.operations.diagnostics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.operations.diagnostics.*;
import com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData;
import javax.sql.DataSource;
import java.sql.*;
import java.time.*;
import java.util.*;

public final class JdbcDiagnosticOperationsStore implements DiagnosticOperationsPort {
    private static final ObjectMapper JSON=new ObjectMapper().findAndRegisterModules();
    private final DataSource source;
    private final Clock clock;
    private static final String TERMINAL="status IN ('COMPLETED','FAILED','CANCELLED')";
    private static final String ELIGIBLE="status IN ('COMPLETED','FAILED')";
    private static final String FAILED="(d.status='FAILED' OR (d.status='COMPLETED' AND d.outcome IN ('NO_RESULTS','CLARIFICATION_REQUIRED')))";
    private static final Set<String> CODES=Set.of("UNKNOWN","OTHER","SAFETY_BLOCKED","OUT_OF_SCOPE","CLARIFY_NEEDED","QU_REJECTED","QU_FALLBACK","NO_CANDIDATES","EVIDENCE_DROPPED","GENERATION_SKIPPED","AI_TIMEOUT","PROVIDER_ERROR","AI_SERVICE_UNAVAILABLE","AI_INVALID_RESPONSE","AI_QUOTA_EXCEEDED","AI_CIRCUIT_OPEN","RUN_TIMEOUT","RUN_DEADLINE_EXCEEDED","RUN_LEASE_EXPIRED");
    private static final String NORMALIZED_CODE="CASE WHEN d.failure_code IS NULL THEN 'UNKNOWN' WHEN d.failure_code IN ("+
            String.join(",",CODES.stream().sorted().map(k->"'"+k+"'").toList())+") THEN d.failure_code ELSE 'OTHER' END";
    private static final String SOURCE="""
        FROM onmaru.discovery_turns t
        JOIN onmaru.discovery_explorations e ON e.id=t.exploration_id
        LEFT JOIN onmaru.identity_members m ON m.id=e.owner_member_id
        LEFT JOIN onmaru.journey_turn_diagnostics d ON d.turn_id=t.id
        WHERE t.created_at>=? AND t.created_at<? AND t.created_at>=?
          AND e.deleted_at IS NULL AND (e.expires_at IS NULL OR e.expires_at>?)
          AND (e.owner_member_id IS NULL OR m.status='ACTIVE')
        """;
    public JdbcDiagnosticOperationsStore(DataSource source,Clock clock) {this.source=source;this.clock=clock;}
    public static boolean validCode(String code){return code==null || CODES.contains(code);}
    private static String code(String value){return value==null?"UNKNOWN":CODES.contains(value)?value:"OTHER";}
    private void bindWindow(PreparedStatement s,Instant from,Instant to) throws SQLException {
        if(from==null||to==null||!from.isBefore(to)||Duration.between(from,to).compareTo(Duration.ofDays(32))>0) throw new IllegalArgumentException("invalid diagnostic window");
        s.setTimestamp(1,Timestamp.from(from));s.setTimestamp(2,Timestamp.from(to));
        s.setTimestamp(3,Timestamp.from(clock.instant().minus(Duration.ofDays(90))));s.setTimestamp(4,Timestamp.from(clock.instant()));
        s.setQueryTimeout(5);
    }
    @Override public List<Failure> failures(Instant from,Instant to,String filter,int limit,Position before) {
        if(limit<1||limit>101||!validCode(filter)) throw new IllegalArgumentException("invalid diagnostic page");
        var sql="SELECT t.id,d.run_id,t.created_at,d.status::text,d.failure_code,d.masked_query,d.step_summary "+SOURCE+" AND "+FAILED+
                (filter==null?"":" AND "+NORMALIZED_CODE+"=?")+(before==null?"":" AND (t.created_at,t.id)<(?,?)")+" ORDER BY t.created_at DESC,t.id DESC LIMIT ?";
        try(var c=source.getConnection();var s=c.prepareStatement(sql)) {
            bindWindow(s,from,to);int i=5;if(filter!=null)s.setString(i++,filter);
            if(before!=null){s.setTimestamp(i++,Timestamp.from(before.receivedAt()));s.setObject(i++,before.turnId());}s.setInt(i,limit);
            try(var r=s.executeQuery()){var out=new ArrayList<Failure>();while(r.next())out.add(new Failure(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getTimestamp(3).toInstant(),r.getString(4),code(r.getString(5)),safeMasked(r.getString(6)),summary(r.getString(7))));return List.copyOf(out);}
        }catch(SQLException e){throw failed();}
    }
    @Override public Optional<Candidate> candidate(UUID turnId) {
        var now=clock.instant();
        try(var c=source.getConnection();var s=c.prepareStatement("SELECT d.masked_query,d.failure_code "+SOURCE+" AND "+FAILED+" AND t.id=?")) {
            // Export uses the full 90-day retention, independently of list page ranges.
            s.setTimestamp(1,Timestamp.from(now.minus(Duration.ofDays(90))));s.setTimestamp(2,Timestamp.from(now.plusSeconds(1)));
            s.setTimestamp(3,Timestamp.from(now.minus(Duration.ofDays(90))));s.setTimestamp(4,Timestamp.from(now));s.setObject(5,turnId);s.setQueryTimeout(5);
            try(var r=s.executeQuery()){if(!r.next())return Optional.empty();var query=safeMasked(r.getString(1));return query==null?Optional.empty():Optional.of(new Candidate(query,code(r.getString(2))));}
        }catch(SQLException e){throw failed();}
    }
    @SuppressWarnings("unchecked") private static Map<String,Object> summary(String value) {
        if(value==null||value.length()>16384)return Map.of();
        try {
            Map<String,Object> input=JSON.readValue(value,Map.class);var filtered=new LinkedHashMap<>(input);
            filtered.remove("backendStage");filtered.remove("backendStatus");
            var out=new LinkedHashMap<>(JourneyDiagnosticData.sanitize(filtered));
            var stage=input.get("backendStage");out.put("backendStage",stage instanceof String && Set.of("LLM","CANDIDATES","PLANNING","EXECUTING","PERSISTING","VALIDATING","QUEUED","UNKNOWN").contains(stage)?stage:"OTHER");
            return Map.copyOf(out);
        }catch(Exception invalid){return Map.of();}
    }
    private static String safeMasked(String text){return text!=null && text.codePointCount(0,text.length())<=240 && !text.matches("(?s).*[\\p{Cc}\\p{Cf}].*")?text:null;}
    private static String count(String condition,String name){return "count(*) FILTER(WHERE "+condition+") AS "+name;}
    @Override public DiagnosticMetrics metrics(Instant from,Instant to) {
        String sql="""
            WITH base AS (SELECT t.id,d.turn_id diagnostic_id,d.status::text,d.outcome,d.failure_code,d.step_summary,
              jsonb_array_length(CASE WHEN jsonb_typeof(t.ordered_refs)='array' THEN t.ordered_refs ELSE '[]'::jsonb END)>0 AS answered,
              NOT EXISTS(SELECT 1 FROM onmaru.discovery_turns first WHERE first.exploration_id=t.exploration_id AND (first.created_at,first.id)<(t.created_at,t.id)) AS first_turn,
              CASE WHEN jsonb_typeof(d.stage_latencies_ms->'backendTotal')='number' THEN
                CASE WHEN (d.stage_latencies_ms->>'backendTotal')::numeric BETWEEN 0 AND 300000 THEN (d.stage_latencies_ms->>'backendTotal')::double precision END END AS latency,
              jsonb_typeof(d.step_summary->'llmUsed')='boolean' AND jsonb_typeof(d.step_summary->'llmFallback')='boolean' AS llm_known,
              d.step_summary->>'llmFallback'='true' OR (d.step_summary->>'llmUsed'='true' AND jsonb_typeof(d.step_summary->'llmFallback')='boolean') AS llm_attempted
            """+SOURCE+") SELECT count(*) AS received,"+
                count("diagnostic_id IS NOT NULL","diagnosed")+","+count(TERMINAL,"terminal")+","+count("status='CANCELLED'","cancelled")+","+
                count(ELIGIBLE+" AND status='COMPLETED' AND answered","answered_count")+","+
                count(ELIGIBLE+" AND NOT(status='COMPLETED' AND answered)","non_answered")+","+
                count("first_turn","first_turns")+","+count("first_turn AND "+TERMINAL,"first_observed")+","+
                count("first_turn AND status='COMPLETED' AND outcome='CLARIFICATION_REQUIRED'","first_clarifications")+","+
                count(ELIGIBLE+" AND llm_attempted","llm_attempted_count")+","+count(ELIGIBLE+" AND step_summary->>'llmFallback'='true'","llm_fallback")+","+
                count(ELIGIBLE+" AND NOT COALESCE(llm_known OR step_summary->>'llmFallback'='true',false)","llm_unknown")+","+
                count(ELIGIBLE+" AND failure_code IN ('AI_TIMEOUT','AI_SERVICE_UNAVAILABLE','AI_CIRCUIT_OPEN','PROVIDER_ERROR')","provider_failures")+","+
                count(ELIGIBLE+" AND latency IS NOT NULL","latency_samples")+","+
                "percentile_cont(0.95) WITHIN GROUP(ORDER BY latency) FILTER(WHERE "+ELIGIBLE+") AS p95,"+
                "percentile_cont(0.95) WITHIN GROUP(ORDER BY latency) FILTER(WHERE status='COMPLETED' AND answered) AS answer_p95,"+
                "percentile_cont(0.95) WITHIN GROUP(ORDER BY latency) FILTER(WHERE status='COMPLETED' AND outcome='CLARIFICATION_REQUIRED') AS clarification_p95,"+
                count(ELIGIBLE+" AND jsonb_typeof(step_summary->'candidateCounts'->'retrieved')='number'","retrieval_observed")+","+
                count(ELIGIBLE+" AND CASE WHEN jsonb_typeof(step_summary->'candidateCounts'->'retrieved')='number' THEN (step_summary->'candidateCounts'->>'retrieved')::numeric>0 ELSE false END","retrieval_nonempty")+","+
                count(ELIGIBLE+" AND jsonb_typeof(step_summary->'evidencePassedCount')='number'","evidence_observed")+","+
                count(ELIGIBLE+" AND CASE WHEN jsonb_typeof(step_summary->'evidencePassedCount')='number' THEN (step_summary->>'evidencePassedCount')::numeric>0 ELSE false END","evidence_passed")+","+
                count(ELIGIBLE+" AND jsonb_typeof(step_summary->'generated')='boolean'","generation_observed")+","+
                count(ELIGIBLE+" AND step_summary->>'generated'='true'","generated")+","+
                count("status='COMPLETED' AND answered AND latency IS NOT NULL","answer_latency_samples")+","+
                count("status='COMPLETED' AND outcome='CLARIFICATION_REQUIRED' AND latency IS NOT NULL","clarification_latency_samples")+" FROM base";
        try(var c=source.getConnection();var s=c.prepareStatement(sql)) {
            bindWindow(s,from,to);try(var r=s.executeQuery()) {r.next();var funnel=new LinkedHashMap<String,Long>();
                for(var key:List.of("retrieval_observed","retrieval_nonempty","evidence_observed","evidence_passed","generation_observed","generated","answer_latency_samples","clarification_latency_samples"))funnel.put(key,r.getLong(key));
                return new DiagnosticMetrics(from,to,r.getLong("received"),r.getLong("diagnosed"),r.getLong("terminal"),r.getLong("cancelled"),r.getLong("answered_count"),r.getLong("non_answered"),r.getLong("first_turns"),r.getLong("first_observed"),r.getLong("first_clarifications"),r.getLong("llm_attempted_count"),r.getLong("llm_fallback"),r.getLong("llm_unknown"),r.getLong("provider_failures"),r.getLong("latency_samples"),(Double)r.getObject("p95"),(Double)r.getObject("answer_p95"),(Double)r.getObject("clarification_p95"),funnel);
            }
        }catch(SQLException e){throw failed();}
    }
    private static IllegalStateException failed(){return new IllegalStateException("diagnostic operations unavailable");}
    private static String json(Object value){try{return JSON.writeValueAsString(value);}catch(Exception e){throw failed();}}
    public void capture(DiagnosticMetrics metrics,String kind,DiagnosticMetrics previous,DiagnosticAlertPolicy policy) {
        if(!Set.of("HOUR","DAY").contains(kind))throw new IllegalArgumentException("invalid bucket kind");
        try(var c=source.getConnection()) {
            c.setAutoCommit(false);
            try {
                try(var s=c.prepareStatement("INSERT INTO onmaru.journey_diagnostic_aggregates(bucket_start,bucket_kind,metrics) VALUES(?,?,?::jsonb) ON CONFLICT(bucket_start,bucket_kind) DO UPDATE SET metrics=EXCLUDED.metrics,updated_at=clock_timestamp()")) {
                    s.setObject(1,metrics.from().atOffset(ZoneOffset.UTC));s.setString(2,kind);s.setString(3,json(metrics));s.setQueryTimeout(5);s.executeUpdate();
                }
                if(kind.equals("HOUR"))for(var rule:policy.exceeded(metrics,previous)) {
                    try(var s=c.prepareStatement("INSERT INTO onmaru.journey_diagnostic_alerts(id,window_start,rule,policy_version,metrics,next_attempt_at,created_at) VALUES(?,?,?,?,?::jsonb,?,?) ON CONFLICT(window_start,rule,policy_version) DO NOTHING")) {
                        s.setObject(1,UUID.randomUUID());s.setObject(2,metrics.from().atOffset(ZoneOffset.UTC));s.setString(3,rule.name());s.setString(4,policy.version());s.setString(5,json(metrics));s.setObject(6,clock.instant().atOffset(ZoneOffset.UTC));s.setObject(7,clock.instant().atOffset(ZoneOffset.UTC));s.setQueryTimeout(5);s.executeUpdate();
                    }
                }
                c.commit();
            }catch(RuntimeException|SQLException e){c.rollback();throw e;}
        }catch(SQLException e){throw failed();}
    }
    @SuppressWarnings("unchecked") public Optional<DiagnosticAlertSink.Alert> claim(Instant now) {
        try(var c=source.getConnection()) {
            c.setAutoCommit(false);
            try {
                try(var s=c.prepareStatement("UPDATE onmaru.journey_diagnostic_alerts SET state='DEAD',lease_token=NULL,lease_until=NULL WHERE id IN (SELECT id FROM onmaru.journey_diagnostic_alerts WHERE state='CLAIMED' AND attempts>=5 AND lease_until<=? ORDER BY lease_until LIMIT 1000 FOR UPDATE SKIP LOCKED)")) {s.setObject(1,now.atOffset(ZoneOffset.UTC));s.setQueryTimeout(5);s.executeUpdate();}
                try(var s=c.prepareStatement("""
                    WITH candidate AS (SELECT id FROM onmaru.journey_diagnostic_alerts
                      WHERE attempts<5 AND window_start>=? AND ((state='PENDING' AND next_attempt_at<=?) OR (state='CLAIMED' AND lease_until<=?))
                      ORDER BY next_attempt_at,id LIMIT 1 FOR UPDATE SKIP LOCKED)
                    UPDATE onmaru.journey_diagnostic_alerts a SET state='CLAIMED',attempts=a.attempts+1,lease_token=?,lease_until=?
                    FROM candidate p WHERE a.id=p.id RETURNING a.id,a.window_start,a.rule,a.metrics,a.lease_token,a.attempts
                    """)) {
                    s.setObject(1,now.minus(Duration.ofDays(90)).atOffset(ZoneOffset.UTC));s.setObject(2,now.atOffset(ZoneOffset.UTC));s.setObject(3,now.atOffset(ZoneOffset.UTC));
                    s.setObject(4,UUID.randomUUID());s.setObject(5,now.plusSeconds(30).atOffset(ZoneOffset.UTC));s.setQueryTimeout(5);
                    Optional<DiagnosticAlertSink.Alert> out;
                    try(var r=s.executeQuery()){out=r.next()?Optional.of(new DiagnosticAlertSink.Alert(r.getObject(1,UUID.class),r.getTimestamp(2).toInstant(),DiagnosticAlertPolicy.Rule.valueOf(r.getString(3)),JSON.readValue(r.getString(4),Map.class),r.getObject(5,UUID.class),r.getInt(6))):Optional.empty();}
                    c.commit();return out;
                }
            }catch(Exception e){c.rollback();throw failed();}
        }catch(SQLException e){throw failed();}
    }
    public boolean acknowledge(DiagnosticAlertSink.Alert alert,Instant now) {
        try(var c=source.getConnection();var s=c.prepareStatement("UPDATE onmaru.journey_diagnostic_alerts SET state='DELIVERED',delivered_at=?,lease_token=NULL,lease_until=NULL WHERE id=? AND state='CLAIMED' AND lease_token=? AND lease_until>?")) {
            s.setObject(1,now.atOffset(ZoneOffset.UTC));s.setObject(2,alert.alertId());s.setObject(3,alert.leaseToken());s.setObject(4,now.atOffset(ZoneOffset.UTC));s.setQueryTimeout(5);return s.executeUpdate()==1;
        }catch(SQLException e){throw failed();}
    }
    public boolean retry(DiagnosticAlertSink.Alert alert,Instant now) {
        try(var c=source.getConnection();var s=c.prepareStatement("UPDATE onmaru.journey_diagnostic_alerts SET state=CASE WHEN attempts>=5 THEN 'DEAD' ELSE 'PENDING' END,next_attempt_at=?,lease_token=NULL,lease_until=NULL WHERE id=? AND state='CLAIMED' AND lease_token=?")) {
            s.setObject(1,now.plusSeconds(Math.min(3600,30L<<(alert.attempt()-1))).atOffset(ZoneOffset.UTC));s.setObject(2,alert.alertId());s.setObject(3,alert.leaseToken());s.setQueryTimeout(5);return s.executeUpdate()==1;
        }catch(SQLException e){throw failed();}
    }
    /** Local-only receiver. A retry after receipt/ack crash has one durable effect. */
    public void deliverLocally(DiagnosticAlertSink.Alert alert) {
        try(var c=source.getConnection();var s=c.prepareStatement("INSERT INTO onmaru.journey_diagnostic_local_receipts(alert_id) VALUES(?) ON CONFLICT(alert_id) DO NOTHING")) {
            s.setObject(1,alert.alertId());s.setQueryTimeout(5);s.executeUpdate();
        }catch(SQLException e){throw failed();}
    }
    public int cleanup(Instant now) {
        try(var c=source.getConnection()) {
            int deleted=0;
            for(var table:List.of("journey_diagnostic_alerts","journey_diagnostic_aggregates")) {
                String col=table.endsWith("alerts")?"window_start":"bucket_start";
                try(var s=c.prepareStatement("DELETE FROM onmaru."+table+" WHERE ctid IN (SELECT ctid FROM onmaru."+table+" WHERE "+col+"<? ORDER BY "+col+" LIMIT 1000 FOR UPDATE SKIP LOCKED)")) {
                    s.setObject(1,now.minus(Duration.ofDays(90)).atOffset(ZoneOffset.UTC));s.setQueryTimeout(5);deleted+=s.executeUpdate();
                }
            }return deleted;
        }catch(SQLException e){throw failed();}
    }
}
