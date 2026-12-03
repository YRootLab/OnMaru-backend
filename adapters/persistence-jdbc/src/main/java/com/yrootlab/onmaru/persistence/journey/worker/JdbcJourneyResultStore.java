package com.yrootlab.onmaru.persistence.journey.worker;

import com.yrootlab.onmaru.journey.worker.JourneyResultStore;
import com.yrootlab.onmaru.journey.worker.PersistJourneyResultCommand;
import com.yrootlab.onmaru.journey.worker.PersistJourneyResultResult;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.StringJoiner;

public final class JdbcJourneyResultStore implements JourneyResultStore {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON=new com.fasterxml.jackson.databind.ObjectMapper();
    private final DataSource dataSource;
    private final Clock clock;

    public JdbcJourneyResultStore(DataSource dataSource) {
        this(dataSource, Clock.systemUTC());
    }

    /**
     * Deadlines are judged with the same clock the worker uses; judging them with the database clock let the two
     * disagree and discard finished results. updated_at stays on the database clock so the row's timestamp
     * constraints hold even when the application clock is behind.
     */
    public JdbcJourneyResultStore(DataSource dataSource, Clock clock) {
        this.dataSource = dataSource;
        this.clock = clock;
    }

    @Override
    public PersistJourneyResultResult persist(PersistJourneyResultCommand command) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var updated = updateBoard(connection, command);
                if (updated) {
                    updateTurnResponse(connection, command);
                    var diagnosticSavepoint = connection.setSavepoint();
                    try {
                        com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore.writeSummary(connection,command.runId(),command.diagnostics());
                    } catch (RuntimeException | SQLException diagnosticFailure) {
                        if (diagnosticFailure instanceof SQLException sqlFailure) {
                            String state=sqlFailure.getSQLState();
                            if(state==null || !(state.startsWith("22") || state.startsWith("23") || state.startsWith("42") || state.equals("P0001"))) throw sqlFailure;
                        }
                        try { connection.rollback(diagnosticSavepoint); }
                        catch(SQLException rollbackFailure) { rollbackFailure.addSuppressed(diagnosticFailure); throw rollbackFailure; }
                        com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.reportFailure("result_summary");
                    }
                    connection.releaseSavepoint(diagnosticSavepoint);
                    connection.commit();
                    return PersistJourneyResultResult.PERSISTED;
                }
                var result = classifyDiscard(connection, command);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException exception) {
                try { connection.rollback(); }
                catch(SQLException rollbackFailure) { rollbackFailure.addSuppressed(exception); throw rollbackFailure; }
                if (exception instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw databaseFailure((SQLException) exception);
            }
        } catch (SQLException exception) {
            throw databaseFailure(exception);
        }
    }

    private boolean updateBoard(java.sql.Connection connection, PersistJourneyResultCommand command)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                     UPDATE onmaru.discovery_explorations exploration
                     SET board = ?::jsonb,
                         need_state = CASE WHEN ? THEN (CASE WHEN ? THEN '{}'::jsonb ELSE exploration.need_state END) || ?::jsonb ELSE exploration.need_state END,
                         shown_place_ids = CASE WHEN ? THEN (
                           SELECT to_jsonb(array_agg(value ORDER BY ord)) FROM (
                             SELECT value, min(ord) AS ord FROM jsonb_array_elements_text(
                               (CASE WHEN ? THEN '[]'::jsonb ELSE COALESCE(exploration.shown_place_ids, '[]'::jsonb) END) || ?::jsonb) WITH ORDINALITY AS x(value, ord)
                             GROUP BY value ORDER BY min(ord) LIMIT 10
                           ) dedup
                         ) ELSE exploration.shown_place_ids END,
                         state_version = state_version + 1,
                         updated_at = CURRENT_TIMESTAMP
                     WHERE exploration.id = ?
                       AND exploration.state_version = ?
                       AND EXISTS (
                           SELECT 1
                           FROM onmaru.discovery_runs run
                           WHERE run.id = ?
                             AND run.exploration_id = exploration.id
                             AND run.status = 'RUNNING'
                             AND run.deadline_at > ?
                       )
                     """)) {
            statement.setString(1, boardJson(command));
            boolean validated = command.updatesContext();
            boolean reset = command.contextTransition() == com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition.RESET;
            statement.setBoolean(2, validated);
            statement.setBoolean(3, reset);
            statement.setString(4, needStateJson(command));
            statement.setBoolean(5, validated);
            statement.setBoolean(6, reset);
            statement.setString(7, refsJson(command));
            statement.setObject(8, command.explorationId());
            statement.setInt(9, command.baseVersion());
            statement.setObject(10, command.runId());
            statement.setTimestamp(11, Timestamp.from(clock.instant()));
            return statement.executeUpdate() == 1;
        }
    }

    private String needStateJson(PersistJourneyResultCommand command) { try { return JSON.writeValueAsString(command.needState()); } catch (Exception e) { throw new IllegalArgumentException("invalid need state", e); } }

    /**
     * Stores the completed turn's public response next to the turn row.
     * Without this, the transcript falls back to an empty TurnResponse and
     * neither the summary nor the outcome reaches the client.
     */
    private void updateTurnResponse(java.sql.Connection connection, PersistJourneyResultCommand command)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                     UPDATE onmaru.discovery_turns
                     SET turn_response = ?::jsonb,
                         ordered_refs = ?::jsonb,
                         place_reasons = ?::jsonb,
                         result_reason = ?,
                         need_state = CASE WHEN ? THEN (SELECT need_state FROM onmaru.discovery_explorations WHERE id = ?) ELSE need_state END
                     WHERE run_id = ?
                     """)) {
            statement.setString(1, turnResponseJson(command));
            statement.setString(2, refsJson(command));
            statement.setString(3, placeReasonsJson(command.placeReasons()));
            statement.setString(4, command.resultReason());
            statement.setBoolean(5, command.updatesContext());
            statement.setObject(6, command.explorationId());
            statement.setObject(7, command.runId());
            statement.executeUpdate();
        }
    }

    private String turnResponseJson(PersistJourneyResultCommand command) {
        var summary = command.summaryText() == null || command.summaryText().isBlank()
                ? "null"
                : "\"" + jsonEscape(command.summaryText()) + "\"";
        return "{\"status\":\"COMPLETED\""
                + ",\"outcome\":\"" + jsonEscape(command.outcome()) + "\""
                + ",\"summary\":" + summary
                + ",\"board\":null,\"proposal\":null,\"clarification\":null,\"error\":null,\"grounding\":" + groundingJson(command) + "}";
    }

    private PersistJourneyResultResult classifyDiscard(
            java.sql.Connection connection,
            PersistJourneyResultCommand command) throws SQLException {
        try (var statement = connection.prepareStatement("""
                     SELECT status::text, deadline_at <= ? AS expired
                     FROM onmaru.discovery_runs
                     WHERE id = ? AND exploration_id = ?
                     """)) {
            statement.setTimestamp(1, Timestamp.from(clock.instant()));
            statement.setObject(2, command.runId());
            statement.setObject(3, command.explorationId());
            try (var result = statement.executeQuery()) {
                if (result.next() && result.getBoolean("expired")) {
                    return PersistJourneyResultResult.DISCARDED_EXPIRED;
                }
                return PersistJourneyResultResult.DISCARDED_TERMINAL;
            }
        }
    }

    private String boardJson(PersistJourneyResultCommand command) {
        var json = new StringBuilder();
        json.append("{\"schemaVersion\":\"1.2\"")
                .append(",\"engine\":\"").append(command.engine().name()).append('"')
                .append(",\"degradedReason\":")
                .append(command.degradedReason() == null ? "null" : "\"" + command.degradedReason().name() + "\"")
                .append(",\"outcome\":\"").append(jsonEscape(command.outcome())).append('"')
                .append(",\"orderedRefs\":").append(refsJson(command));
        if (command.placeReasons() != null && !command.placeReasons().isEmpty()) {
            json.append(",\"placeReasons\":").append(placeReasonsJson(command.placeReasons()));
        }
        if (command.summaryText() != null && !command.summaryText().isBlank()) {
            json.append(",\"summaryText\":\"").append(jsonEscape(command.summaryText())).append('"');
        }
        json.append(",\"grounding\":").append(groundingJson(command));
        json.append('}');
        return json.toString();
    }

    private String groundingJson(PersistJourneyResultCommand command) {
        try{return JSON.writeValueAsString(command.grounding());}
        catch(com.fasterxml.jackson.core.JsonProcessingException invalidMetadata){throw new IllegalArgumentException("invalid grounding metadata");}
    }

    private String placeReasonsJson(java.util.Map<String, String> placeReasons) {
        var joiner = new StringJoiner(",", "{", "}");
        for (var entry : placeReasons.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            joiner.add("\"" + jsonEscape(entry.getKey()) + "\":\"" + jsonEscape(entry.getValue()) + "\"");
        }
        return joiner.toString();
    }

    private String refsJson(PersistJourneyResultCommand command) {
        var joiner = new StringJoiner(",", "[", "]");
        for (var ref : command.orderedRefs()) {
            joiner.add("\"" + jsonEscape(ref) + "\"");
        }
        return joiner.toString();
    }

    private String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        var escaped = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            switch (ch) {
                case '\\' -> escaped.append("\\\\");
                case '"' -> escaped.append("\\\"");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) ch));
                    } else {
                        escaped.append(ch);
                    }
                }
            }
        }
        return escaped.toString();
    }

    private RuntimeException databaseFailure(SQLException exception) {
        return new IllegalStateException("journey result persistence failed", exception);
    }
}
