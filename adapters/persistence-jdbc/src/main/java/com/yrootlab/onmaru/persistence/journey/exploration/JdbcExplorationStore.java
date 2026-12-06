package com.yrootlab.onmaru.persistence.journey.exploration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.actions.ResourceRef;
import com.yrootlab.onmaru.journey.exploration.ExplorationActor;
import com.yrootlab.onmaru.journey.exploration.ExplorationActorType;
import com.yrootlab.onmaru.journey.exploration.ExplorationClarification;
import com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException;
import com.yrootlab.onmaru.journey.exploration.ExplorationPage;
import com.yrootlab.onmaru.journey.exploration.ExplorationRun;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunOutcome;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.exploration.ExplorationState;
import com.yrootlab.onmaru.journey.exploration.ExplorationStore;
import com.yrootlab.onmaru.journey.exploration.ExplorationSummary;
import com.yrootlab.onmaru.journey.exploration.ExplorationTurn;
import com.yrootlab.onmaru.journey.exploration.ExplorationTurnPage;
import com.yrootlab.onmaru.journey.exploration.PersistedExplorationBoard;
import com.yrootlab.onmaru.journey.exploration.StoredExplorationTurn;
import com.yrootlab.onmaru.journey.exploration.TurnResponse;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;

public final class JdbcExplorationStore implements ExplorationStore {

    private static final Duration GUEST_RETENTION = Duration.ofHours(24);
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public JdbcExplorationStore(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    @Override
    public void create(ExplorationState state, UUID initialTurnId, String query, Instant createdAt) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                create(connection, state, initialTurnId, query, createdAt);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw new RuntimeException("Failed to create exploration", exception);
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Database connection failure", exception);
        }
    }

    /** Connection-aware create core. The caller owns transaction lifecycle. */
    public void create(Connection connection, ExplorationState state, UUID initialTurnId,
                       String query, Instant createdAt) throws SQLException {
        insertExploration(connection, state, query, createdAt);
        if (state.latestRun() != null) {
            insertRun(connection, state.id(), state.owner(), state.latestRun(), state.stateVersion());
        }
        insertTurn(connection, state.id(), new StoredExplorationTurn(
                initialTurnId, state.stateVersion(), query, state.regionCode(), null,
                state.latestRun(), createdAt));
    }

    @Override
    public void create(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                       ExplorationState state, UUID initialTurnId, String query, Instant createdAt) {
        context.execute(connection -> {
            try { create(connection, state, initialTurnId, query, createdAt); }
            catch (SQLException e) { throw new RuntimeException("Failed to create exploration", e); }
            return null;
        });
    }

    @Override
    public Optional<ExplorationState> find(UUID explorationId) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT e.id, e.owner_member_id, e.owner_guest_id, e.state_version, e.region_id,
                            e.board::text AS board_json,
                            e.pinned_refs::text AS pinned_json,
                            e.excluded_refs::text AS excluded_json,
                            e.need_state::text AS need_state_json,
                            e.shown_place_ids::text AS shown_json,
                            latest_turn.region_code AS region_code,
                            e.expires_at, e.deleted_at, e.created_at, e.updated_at,
                            r.id AS run_id, r.status AS run_status, r.engine AS run_engine,
                            r.stage AS run_stage, r.outcome AS run_outcome,
                            r.clarification::text AS run_clarification, r.loop_round AS run_loop_round,
                            r.created_at AS run_created_at, r.started_at AS run_started_at,
                            r.deadline_at AS run_deadline_at,
                            r.degraded_reason AS run_degraded_reason,
                            r.retry_after_ms AS run_retry_after_ms,
                            r.error_code AS run_error_code
                     FROM onmaru.discovery_explorations e
                     LEFT JOIN LATERAL (
                         SELECT * FROM onmaru.discovery_runs
                         WHERE exploration_id = e.id
                         ORDER BY created_at DESC
                         LIMIT 1
                     ) r ON true
                     LEFT JOIN LATERAL (
                         SELECT region_code FROM onmaru.discovery_turns
                         WHERE exploration_id = e.id
                         ORDER BY created_at DESC, id DESC
                         LIMIT 1
                     ) latest_turn ON true
                     WHERE e.id = ? AND e.deleted_at IS NULL
                     """)) {
            statement.setObject(1, explorationId);
            try (var rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapState(rs));
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to find exploration", exception);
        }
    }

    @Override
    public Optional<StoredExplorationTurn> findTurn(UUID explorationId, UUID clientTurnId) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT t.client_turn_id, t.base_version, t.query, t.region_code,
                            t.clarification_id, t.clarification, t.created_at,
                            t.need_state::text AS turn_need_state_json,
                            r.id AS run_id, r.status AS run_status, r.engine AS run_engine,
                            r.stage AS run_stage, r.outcome AS run_outcome,
                            r.clarification::text AS run_clarification, r.loop_round AS run_loop_round,
                            r.created_at AS run_created_at, r.started_at AS run_started_at,
                            r.deadline_at AS run_deadline_at,
                            r.degraded_reason AS run_degraded_reason,
                            r.retry_after_ms AS run_retry_after_ms,
                            r.error_code AS run_error_code
                     FROM onmaru.discovery_turns t
                     LEFT JOIN onmaru.discovery_runs r ON r.id = t.run_id
                     WHERE t.exploration_id = ? AND t.client_turn_id = ?
                     """)) {
            statement.setObject(1, explorationId);
            statement.setObject(2, clientTurnId);
            try (var rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapTurn(rs));
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to find exploration turn", exception);
        }
    }

    @Override
    public void appendTurn(UUID explorationId, StoredExplorationTurn turn) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                appendTurn(connection, explorationId, turn);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw new RuntimeException("Failed to append turn", exception);
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Database connection failure", exception);
        }
    }

    /** Connection-aware append core. The caller owns transaction lifecycle. */
    public void appendTurn(Connection connection, UUID explorationId, StoredExplorationTurn turn)
            throws SQLException {
        if (turn.run() != null) {
            var actor = findOwner(connection, explorationId);
            insertRun(connection, explorationId, actor, turn.run(), turn.baseVersion());
        }
        insertTurn(connection, explorationId, turn);
    }

    @Override
    public void appendTurn(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                           UUID explorationId, StoredExplorationTurn turn) {
        context.execute(connection -> {
            try { appendTurn(connection, explorationId, turn); }
            catch (SQLException e) { throw new RuntimeException("Failed to append exploration turn", e); }
            return null;
        });
    }

    @Override
    public void update(ExplorationState state) {
        try (var connection = dataSource.getConnection();
            ) {
            update(connection, state);
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to update exploration state", exception);
        }
    }

    /** Connection-aware update core. The caller owns transaction lifecycle. */
    public void update(Connection connection, ExplorationState state) throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE onmaru.discovery_explorations
                SET state_version = ?, pinned_refs = ?::jsonb, excluded_refs = ?::jsonb, updated_at = ?
                WHERE id = ? AND deleted_at IS NULL
                """)) {
            statement.setInt(1, state.stateVersion());
            statement.setString(2, serializeRefs(state.pinnedRefs()));
            statement.setString(3, serializeRefs(state.excludedRefs()));
            statement.setTimestamp(4, Timestamp.from(state.updatedAt()));
            statement.setObject(5, state.id());
            statement.executeUpdate();
        }
    }

    @Override
    public void update(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                       ExplorationState state) {
        context.execute(connection -> {
            try { update(connection, state); }
            catch (SQLException e) { throw new RuntimeException("Failed to update exploration state", e); }
            return null;
        });
    }

    @Override
    public ExplorationRun claimRun(UUID explorationId, UUID runId, Instant startedAt, String stage) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     UPDATE onmaru.discovery_runs
                     SET status = 'RUNNING', stage = ?, started_at = ?
                     WHERE id = ? AND exploration_id = ? AND status = 'QUEUED'
                     RETURNING id, engine, created_at, deadline_at
                     """)) {
            statement.setString(1, stage);
            statement.setTimestamp(2, Timestamp.from(startedAt));
            statement.setObject(3, runId);
            statement.setObject(4, explorationId);
            try (var rs = statement.executeQuery()) {
                if (rs.next()) {
                    return new ExplorationRun(
                            runId,
                            ExplorationRunStatus.RUNNING,
                            rs.getString("engine"),
                            stage,
                            null,
                            null,
                            rs.getTimestamp("created_at").toInstant(),
                            startedAt,
                            rs.getTimestamp("deadline_at").toInstant()
                    );
                }
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to claim run", exception);
        }
        return findRun(explorationId, runId).orElseThrow(ExplorationNotFoundException::new);
    }

    @Override
    public ExplorationRun finishRun(
            UUID explorationId,
            UUID runId,
            ExplorationRunStatus terminalStatus,
            ExplorationRunOutcome outcome,
            Instant finishedAt) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     UPDATE onmaru.discovery_runs
                     SET status = ?::onmaru.discovery_run_status, outcome = ?, stage = NULL
                     WHERE id = ? AND exploration_id = ? AND status IN ('QUEUED', 'RUNNING')
                     RETURNING id, engine, created_at, started_at, deadline_at,
                               degraded_reason, retry_after_ms, error_code, loop_round
                     """)) {
            statement.setString(1, terminalStatus.name());
            statement.setString(2, outcome != null ? outcome.name() : null);
            statement.setObject(3, runId);
            statement.setObject(4, explorationId);
            try (var rs = statement.executeQuery()) {
                if (rs.next()) {
                    return new ExplorationRun(
                            runId,
                            terminalStatus,
                            rs.getString("engine"),
                            null,
                            outcome,
                            null,
                            rs.getTimestamp("created_at").toInstant(),
                            rs.getTimestamp("started_at") != null ? rs.getTimestamp("started_at").toInstant() : null,
                            rs.getTimestamp("deadline_at").toInstant(),
                            rs.getString("degraded_reason"),
                            rs.getLong("retry_after_ms"),
                            rs.getString("error_code"),
                            rs.getInt("loop_round")
                    );
                }
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to finish run", exception);
        }
        return findRun(explorationId, runId).orElseThrow(ExplorationNotFoundException::new);
    }

    @Override
    public ExplorationPage list(ExplorationActor actor, int limit, String cursor, Instant now) {
        var queryLimit = Math.min(Math.max(limit, 1), 50);
        var cursorTime = decodeCursor(cursor);

        String sql = """
                SELECT e.id, e.title, e.last_user_query_preview, e.updated_at,
                       r.status AS latest_run_status
                FROM onmaru.discovery_explorations e
                LEFT JOIN LATERAL (
                    SELECT status FROM onmaru.discovery_runs
                    WHERE exploration_id = e.id
                    ORDER BY created_at DESC
                    LIMIT 1
                ) r ON true
                WHERE e.deleted_at IS NULL
                  AND (e.expires_at IS NULL OR e.expires_at > ?)
                  AND (%s = ?)
                  AND (?::timestamptz IS NULL OR e.updated_at < ?::timestamptz)
                ORDER BY e.updated_at DESC, e.id DESC
                LIMIT ?
                """.formatted(actor.type() == ExplorationActorType.MEMBER ? "e.owner_member_id" : "e.owner_guest_id");

        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setObject(2, UUID.fromString(actor.subject()));
            if (cursorTime != null) {
                statement.setTimestamp(3, Timestamp.from(cursorTime));
                statement.setTimestamp(4, Timestamp.from(cursorTime));
            } else {
                statement.setNull(3, Types.TIMESTAMP);
                statement.setNull(4, Types.TIMESTAMP);
            }
            statement.setInt(5, queryLimit + 1);

            var items = new ArrayList<ExplorationSummary>();
            try (var rs = statement.executeQuery()) {
                while (rs.next()) {
                    var id = (UUID) rs.getObject("id");
                    var queryPreview = rs.getString("last_user_query_preview");
                    var title = displayTitle(rs.getString("title"), queryPreview);
                    var runStatusStr = rs.getString("latest_run_status");
                    ExplorationRunStatus runStatus = runStatusStr != null ? ExplorationRunStatus.valueOf(runStatusStr) : null;
                    var updatedAt = rs.getTimestamp("updated_at").toInstant();
                    items.add(new ExplorationSummary(id, title, queryPreview, runStatus, 0, 0, updatedAt));
                }
            }

            boolean hasMore = items.size() > queryLimit;
            if (hasMore) {
                items.remove(items.size() - 1);
            }
            String nextCursor = null;
            if (hasMore && !items.isEmpty()) {
                nextCursor = encodeCursor(items.get(items.size() - 1).updatedAt());
            }

            long totalCount = countExplorations(connection, actor, now);
            return new ExplorationPage(items, totalCount, nextCursor, hasMore);
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to list explorations", exception);
        }
    }

    @Override
    public ExplorationTurnPage listTurns(UUID explorationId, int limit, String cursor) {
        var queryLimit = Math.min(Math.max(limit, 1), 50);
        var cursorTime = decodeCursor(cursor);

        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT t.client_turn_id, t.query, t.created_at, t.turn_response, t.ordered_refs::text AS ordered_refs_json, t.place_reasons::text AS place_reasons_json, t.result_reason AS result_reason,
                            r.id AS run_id, r.status AS run_status, r.outcome AS run_outcome,
                            r.error_code AS run_error_code, r.degraded_reason AS run_degraded_reason,
                            r.clarification::text AS run_clarification
                     FROM onmaru.discovery_turns t
                     LEFT JOIN onmaru.discovery_runs r ON r.id = t.run_id
                     WHERE t.exploration_id = ?
                       AND (?::timestamptz IS NULL OR t.created_at < ?::timestamptz)
                     ORDER BY t.created_at DESC, t.id DESC
                     LIMIT ?
                     """)) {
            statement.setObject(1, explorationId);
            if (cursorTime != null) {
                statement.setTimestamp(2, Timestamp.from(cursorTime));
                statement.setTimestamp(3, Timestamp.from(cursorTime));
            } else {
                statement.setNull(2, Types.TIMESTAMP);
                statement.setNull(3, Types.TIMESTAMP);
            }
            statement.setInt(4, queryLimit + 1);

            var items = new ArrayList<ExplorationTurn>();
            try (var rs = statement.executeQuery()) {
                while (rs.next()) {
                    var turnId = (UUID) rs.getObject("client_turn_id");
                    var query = rs.getString("query");
                    var createdAt = rs.getTimestamp("created_at").toInstant();
                    var runId = (UUID) rs.getObject("run_id");
                    var responseJson = rs.getString("turn_response");
                    var runStatus = rs.getString("run_status");
                    var runOutcome = rs.getString("run_outcome");
                    var runErrorCode = rs.getString("run_error_code");
                    var runDegradedReason = rs.getString("run_degraded_reason");

                    TurnResponse turnResponse = parseTurnResponse(
                            responseJson, runId, runStatus, runOutcome, runErrorCode, runDegradedReason,
                            rs.getString("run_clarification"));
                    items.add(new ExplorationTurn(turnId, query, createdAt, runId, turnResponse,
                            parseOrderedRefs(rs.getString("ordered_refs_json")),
                            parsePlaceReasons(rs.getString("place_reasons_json")),
                            rs.getString("result_reason")));
                }
            }

            boolean hasMore = items.size() > queryLimit;
            if (hasMore) {
                items.remove(items.size() - 1);
            }
            String nextCursor = null;
            if (hasMore && !items.isEmpty()) {
                nextCursor = encodeCursor(items.get(items.size() - 1).createdAt());
            }

            return new ExplorationTurnPage(items, nextCursor, hasMore);
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to list turns", exception);
        }
    }

    @Override
    public boolean delete(ExplorationActor actor, UUID explorationId, Instant deletedAt) {
        String ownerCol = actor.type() == ExplorationActorType.MEMBER ? "owner_member_id" : "owner_guest_id";
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (var owned = connection.prepareStatement("SELECT id FROM onmaru.discovery_explorations WHERE id=? AND " + ownerCol + "=? AND deleted_at IS NULL FOR UPDATE")) {
                    owned.setObject(1, explorationId); owned.setObject(2, UUID.fromString(actor.subject()));
                    try (var row=owned.executeQuery()) { if(!row.next()) { connection.commit(); return false; } }
                }
                // Run transitions acquire the diagnostic lifecycle lock. Keep the same run -> lifecycle lock order.
                cancelActiveRuns(connection, explorationId);
                try (var statement=connection.prepareStatement("UPDATE onmaru.discovery_explorations SET deleted_at=? WHERE id=?")) {
                    statement.setTimestamp(1, Timestamp.from(deletedAt)); statement.setObject(2, explorationId); statement.executeUpdate();
                }
                connection.commit(); return true;
            } catch (RuntimeException | SQLException exception) {
                connection.rollback(); throw new RuntimeException("Failed to delete exploration", exception);
            }
        } catch (SQLException exception) { throw new RuntimeException("Database failure", exception); }
    }

    @Override
    public void deleteExpiredGuests(Instant now) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     UPDATE onmaru.discovery_explorations
                     SET deleted_at = ?
                     WHERE owner_guest_id IS NOT NULL
                       AND expires_at IS NOT NULL
                       AND expires_at <= ?
                       AND deleted_at IS NULL
                     """)) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setTimestamp(2, Timestamp.from(now));
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to expire guest explorations", exception);
        }
    }

    private void insertExploration(
            Connection connection,
            ExplorationState state,
            String query,
            Instant createdAt) throws SQLException {
        Instant expiresAt = null;
        if (state.owner().type() == ExplorationActorType.GUEST) {
            expiresAt = createdAt.plus(GUEST_RETENTION);
        }
        var title = displayTitle(null, query);
        var preview = query.length() > 160 ? query.substring(0, 160) : query;

        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.discovery_explorations (
                    id, owner_member_id, owner_guest_id, state_version,
                    pinned_refs, excluded_refs, need_state, shown_place_ids, expires_at, created_at, updated_at,
                    title, last_user_query_preview
                ) VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?)
                """)) {
            statement.setObject(1, state.id());
            if (state.owner().type() == ExplorationActorType.MEMBER) {
                statement.setObject(2, UUID.fromString(state.owner().subject()));
                statement.setNull(3, Types.OTHER);
            } else {
                statement.setNull(2, Types.OTHER);
                statement.setObject(3, UUID.fromString(state.owner().subject()));
            }
            statement.setInt(4, state.stateVersion());
            statement.setString(5, serializeRefs(state.pinnedRefs()));
            statement.setString(6, serializeRefs(state.excludedRefs()));
            statement.setString(7, serializeJson(state.needState()));
            statement.setString(8, serializeJson(state.shownPlaceIds()));
            if (expiresAt != null) {
                statement.setTimestamp(9, Timestamp.from(expiresAt));
            } else {
                statement.setNull(9, Types.TIMESTAMP);
            }
            statement.setTimestamp(10, Timestamp.from(createdAt));
            statement.setTimestamp(11, Timestamp.from(state.updatedAt()));
            statement.setString(12, title);
            statement.setString(13, preview);
            statement.executeUpdate();
        }
    }

    private void insertRun(
            Connection connection,
            UUID explorationId,
            ExplorationActor actor,
            ExplorationRun run,
            int baseVersion) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.discovery_runs (
                    id, exploration_id, actor_key, base_version, status, stage, outcome,
                    clarification, created_at, deadline_at, started_at, generation, engine,
                    degraded_reason, retry_after_ms, error_code, loop_round
                ) VALUES (?, ?, ?, ?, ?::onmaru.discovery_run_status, ?, ?, ?::jsonb, ?, ?, ?, 1, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO NOTHING
                """)) {
            statement.setObject(1, run.id());
            statement.setObject(2, explorationId);
            statement.setString(3, actor.type().name().toLowerCase() + ":" + actor.subject());
            statement.setInt(4, baseVersion);
            statement.setString(5, run.status().name());
            statement.setString(6, run.stage());
            statement.setString(7, run.outcome() != null ? run.outcome().name() : null);
            String clarificationJson = serializeClarification(run.clarification());
            if (clarificationJson != null) {
                statement.setString(8, clarificationJson);
            } else {
                statement.setNull(8, Types.VARCHAR);
            }
            statement.setTimestamp(9, Timestamp.from(run.createdAt()));
            statement.setTimestamp(10, Timestamp.from(run.deadlineAt()));
            if (run.startedAt() != null) {
                statement.setTimestamp(11, Timestamp.from(run.startedAt()));
            } else {
                statement.setNull(11, Types.TIMESTAMP);
            }
            statement.setString(12, run.engine() != null ? run.engine() : "BASELINE");
            if (run.degradedReason() != null) {
                statement.setString(13, run.degradedReason());
            } else {
                statement.setNull(13, Types.VARCHAR);
            }
            statement.setLong(14, run.retryAfterMs());
            if (run.errorCode() != null) {
                statement.setString(15, run.errorCode());
            } else {
                statement.setNull(15, Types.VARCHAR);
            }
            statement.setInt(16, run.loopRound());
            statement.executeUpdate();
        }
    }

    private void insertTurn(
            Connection connection,
            UUID explorationId,
            StoredExplorationTurn turn) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.discovery_turns (
                    id, exploration_id, client_turn_id, query, base_version, region_code,
                    clarification_id, clarification, decision, loop_round, run_id, created_at, need_state
                ) VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?::jsonb)
                """)) {
            statement.setObject(1, explorationId);
            statement.setObject(2, turn.clientTurnId());
            statement.setString(3, turn.query());
            statement.setInt(4, turn.baseVersion());
            statement.setString(5, turn.regionCode());
            statement.setString(6, turn.clarificationId());
            statement.setString(7, answerJson(turn));
            statement.setString(8, turn.clarificationId() == null ? null : "ANSWERED");
            statement.setInt(9, turn.run() == null ? 0 : turn.run().loopRound());
            if (turn.run() != null) {
                statement.setObject(10, turn.run().id());
            } else {
                statement.setNull(10, Types.OTHER);
            }
            statement.setTimestamp(11, Timestamp.from(turn.createdAt()));
            statement.setString(12, serializeJson(turn.needState()));
            statement.executeUpdate();
        }
    }

    private ExplorationActor findOwner(Connection connection, UUID explorationId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT owner_member_id, owner_guest_id
                FROM onmaru.discovery_explorations
                WHERE id = ?
                """)) {
            statement.setObject(1, explorationId);
            try (var rs = statement.executeQuery()) {
                if (rs.next()) {
                    var memberId = (UUID) rs.getObject("owner_member_id");
                    if (memberId != null) {
                        return ExplorationActor.member(memberId);
                    }
                    var guestId = (UUID) rs.getObject("owner_guest_id");
                    return ExplorationActor.guest(guestId.toString());
                }
            }
        }
        throw new ExplorationNotFoundException();
    }

    private void cancelActiveRuns(Connection connection, UUID explorationId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE onmaru.discovery_runs
                SET status = 'CANCELLED', stage = NULL
                WHERE exploration_id = ? AND status IN ('QUEUED', 'RUNNING')
                """)) {
            statement.setObject(1, explorationId);
            statement.executeUpdate();
        }
    }

    private long countExplorations(Connection connection, ExplorationActor actor, Instant now) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                FROM onmaru.discovery_explorations
                WHERE deleted_at IS NULL
                  AND (expires_at IS NULL OR expires_at > ?)
                  AND (%s = ?)
                """.formatted(actor.type() == ExplorationActorType.MEMBER ? "owner_member_id" : "owner_guest_id");
        try (var statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.setObject(2, UUID.fromString(actor.subject()));
            try (var rs = statement.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        }
        return 0;
    }

    private Optional<ExplorationRun> findRun(UUID explorationId, UUID runId) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT id, status, engine, stage, outcome, clarification::text AS clarification,
                            created_at, started_at, deadline_at,
                            degraded_reason, retry_after_ms, error_code, loop_round
                     FROM onmaru.discovery_runs
                     WHERE id = ? AND exploration_id = ?
                     """)) {
            statement.setObject(1, runId);
            statement.setObject(2, explorationId);
            try (var rs = statement.executeQuery()) {
                if (rs.next()) {
                    var status = ExplorationRunStatus.valueOf(rs.getString("status"));
                    var outcomeStr = rs.getString("outcome");
                    var outcome = outcomeStr != null ? ExplorationRunOutcome.valueOf(outcomeStr) : null;
                    var clarification = parseClarification(rs.getString("clarification"));
                    return Optional.of(new ExplorationRun(
                            runId,
                            status,
                            rs.getString("engine"),
                            rs.getString("stage"),
                            outcome,
                            clarification,
                            rs.getTimestamp("created_at").toInstant(),
                            rs.getTimestamp("started_at") != null ? rs.getTimestamp("started_at").toInstant() : null,
                            rs.getTimestamp("deadline_at").toInstant(),
                            rs.getString("degraded_reason"),
                            rs.getLong("retry_after_ms"),
                            rs.getString("error_code"),
                            rs.getInt("loop_round")
                    ));
                }
            }
        } catch (SQLException exception) {
            throw new RuntimeException("Failed to find run", exception);
        }
        return Optional.empty();
    }

    private ExplorationState mapState(ResultSet rs) throws SQLException {
        var id = (UUID) rs.getObject("id");
        var memberId = (UUID) rs.getObject("owner_member_id");
        var guestId = (UUID) rs.getObject("owner_guest_id");
        var actor = memberId != null ? ExplorationActor.member(memberId) : ExplorationActor.guest(guestId.toString());
        var stateVersion = rs.getInt("state_version");
        var regionCode = rs.getString("region_code");
        var board = parseBoard(rs.getString("board_json"));
        var pinnedRefs = parseRefs(rs.getString("pinned_json"));
        var excludedRefs = parseRefs(rs.getString("excluded_json"));
        var updatedAt = rs.getTimestamp("updated_at").toInstant();

        ExplorationRun run = null;
        var runId = (UUID) rs.getObject("run_id");
        if (runId != null) {
            var status = ExplorationRunStatus.valueOf(rs.getString("run_status"));
            var outcomeStr = rs.getString("run_outcome");
            var outcome = outcomeStr != null ? ExplorationRunOutcome.valueOf(outcomeStr) : null;
            var clarification = parseClarification(rs.getString("run_clarification"));
            run = new ExplorationRun(
                    runId,
                    status,
                    rs.getString("run_engine"),
                    rs.getString("run_stage"),
                    outcome,
                    clarification,
                    rs.getTimestamp("run_created_at").toInstant(),
                    rs.getTimestamp("run_started_at") != null ? rs.getTimestamp("run_started_at").toInstant() : null,
                    rs.getTimestamp("run_deadline_at").toInstant(),
                    rs.getString("run_degraded_reason"),
                    rs.getLong("run_retry_after_ms"),
                    rs.getString("run_error_code"),
                    rs.getInt("run_loop_round")
            );
        }

        return new ExplorationState(id, actor, stateVersion, regionCode, run, updatedAt, board, pinnedRefs, excludedRefs,
                parseStringMap(rs.getString("need_state_json")), parseStringArray(rs.getString("shown_json")));
    }

    private java.util.Map<String,List<String>> parseStringMap(String json) { try { if (json == null) return Map.of(); JsonNode n=objectMapper.readTree(json); if(!n.isObject()) return Map.of(); var m=new HashMap<String,List<String>>(); n.fields().forEachRemaining(e->{if(e.getValue().isArray()){var l=new ArrayList<String>();e.getValue().forEach(v->{if(v.isTextual())l.add(v.asText());});m.put(e.getKey(),List.copyOf(l));}}); return Map.copyOf(m);} catch(Exception e){return Map.of();} }
    private List<String> parseStringArray(String json) { try { if(json==null)return List.of(); JsonNode n=objectMapper.readTree(json); if(!n.isArray())return List.of(); var l=new ArrayList<String>(); n.forEach(v->{if(v.isTextual())l.add(v.asText());}); return List.copyOf(l);} catch(Exception e){return List.of();} }

    private PersistedExplorationBoard parseBoard(String boardJson) {
        if (boardJson == null || boardJson.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(boardJson);
            if (!root.isObject()) {
                return null;
            }
            String engine = nullableText(root.get("engine"));
            String degradedReason = nullableText(root.get("degradedReason"));
            String outcome = nullableText(root.get("outcome"));
            var orderedRefs = new ArrayList<String>();
            JsonNode refsNode = root.get("orderedRefs");
            if (refsNode != null && refsNode.isArray()) {
                for (JsonNode item : refsNode) {
                    if (item.isTextual() && !item.asText().isBlank()) {
                        orderedRefs.add(item.asText());
                    }
                }
            }
            var placeReasons = new java.util.LinkedHashMap<String, String>();
            JsonNode reasonsNode = root.get("placeReasons");
            if (reasonsNode != null && reasonsNode.isObject()) {
                for (var entry : reasonsNode.properties()) {
                    if (entry.getValue().isTextual() && !entry.getValue().asText().isBlank()) {
                        placeReasons.put(entry.getKey(), entry.getValue().asText());
                    }
                }
            }
            String summaryText = nullableText(root.get("summaryText"));
            return new PersistedExplorationBoard(engine, degradedReason, outcome, orderedRefs, placeReasons, summaryText,parseGrounding(root.get("grounding")));
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }

    private String serializeRefs(List<ResourceRef> refs) {
        if (refs == null || refs.isEmpty()) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(refs);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize resource refs", exception);
        }
    }
    private String serializeJson(Object value) { try { return objectMapper.writeValueAsString(value); } catch (JsonProcessingException e) { throw new IllegalStateException("Failed to serialize context", e); } }

    private List<ResourceRef> parseRefs(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode array = objectMapper.readTree(json);
            if (!array.isArray()) {
                return List.of();
            }
            var refs = new ArrayList<ResourceRef>();
            for (JsonNode item : array) {
                if (item.isObject()) {
                    String type = item.path("type").asText("PLACE");
                    String id = item.path("id").asText("");
                    if ("PLACE".equals(type) && !id.isBlank()) {
                        refs.add(new ResourceRef("PLACE", id));
                    }
                } else if (item.isTextual() && !item.asText().isBlank()) {
                    refs.add(new ResourceRef("PLACE", item.asText()));
                }
            }
            return List.copyOf(refs);
        } catch (JsonProcessingException ignored) {
            return List.of();
        }
    }

    private String serializeClarification(ExplorationClarification clarification) {
        if (clarification == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(clarification);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize exploration clarification", exception);
        }
    }

    private ExplorationClarification parseClarification(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (!root.isObject()) {
                return null;
            }
            String id = nullableText(root.get("id"));
            String reason = nullableText(root.get("reason"));
            String question = nullableText(root.get("question"));
            if (id == null || reason == null || question == null) {
                return null;
            }
            boolean allowFreeText = root.path("allowFreeText").asBoolean(true);
            String slot = nullableText(root.get("slot"));
            if (slot == null) {
                slot = clarificationSlot(id, reason);
            }
            String preface = nullableText(root.get("preface"));
            var options = new ArrayList<ExplorationClarification.Choice>();
            JsonNode optionNodes = root.path("options");
            if (optionNodes.isArray()) {
                for (JsonNode option : optionNodes) {
                    String optionId = nullableText(option.get("id"));
                    String label = nullableText(option.get("label"));
                    if (optionId == null || label == null) {
                        return null;
                    }
                    options.add(new ExplorationClarification.Choice(optionId, label));
                }
            }
            int round = root.path("round").asInt(1);
            int maxRounds = root.path("maxRounds").asInt(3);
            if (round < 1 || maxRounds < 2 || maxRounds > 5 || round > maxRounds) {
                return null;
            }
            return new ExplorationClarification(id, reason, slot, preface, question, options,
                    allowFreeText, root.path("allowSkip").asBoolean(false), round, maxRounds);
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }

    private static String clarificationSlot(String id, String reason) {
        if ("region".equals(id) || (reason != null && reason.startsWith("REGION_"))) return "region";
        return switch (id == null ? "" : id) {
            case "CHOOSE_TARGET" -> "target";
            case "RESOLVE_CONDITIONS" -> "conditions";
            case "PRESERVE_MEANING" -> "meaning";
            default -> "scope";
        };
    }

    private static String nullableText(JsonNode node) {
        return node != null && node.isTextual() && !node.asText().isBlank() ? node.asText() : null;
    }

    private StoredExplorationTurn mapTurn(ResultSet rs) throws SQLException {
        var clientTurnId = (UUID) rs.getObject("client_turn_id");
        var baseVersion = rs.getInt("base_version");
        var query = rs.getString("query");
        var regionCode = rs.getString("region_code");
        var clarificationId = rs.getString("clarification_id");
        Map<?, ?> answer = readAnswer(rs.getString("clarification"));
        var createdAt = rs.getTimestamp("created_at").toInstant();

        ExplorationRun run = null;
        var runId = (UUID) rs.getObject("run_id");
        if (runId != null) {
            var status = ExplorationRunStatus.valueOf(rs.getString("run_status"));
            var outcomeStr = rs.getString("run_outcome");
            var outcome = outcomeStr != null ? ExplorationRunOutcome.valueOf(outcomeStr) : null;
            var clarification = parseClarification(rs.getString("run_clarification"));
            run = new ExplorationRun(
                    runId,
                    status,
                    rs.getString("run_engine"),
                    rs.getString("run_stage"),
                    outcome,
                    clarification,
                    rs.getTimestamp("run_created_at").toInstant(),
                    rs.getTimestamp("run_started_at") != null ? rs.getTimestamp("run_started_at").toInstant() : null,
                    rs.getTimestamp("run_deadline_at").toInstant(),
                    rs.getString("run_degraded_reason"),
                    rs.getLong("run_retry_after_ms"),
                    rs.getString("run_error_code"),
                    rs.getInt("run_loop_round")
            );
        }

        return new StoredExplorationTurn(clientTurnId, baseVersion, query, regionCode, clarificationId,
                value(answer, "slot"), value(answer, "optionId"), value(answer, "choiceId"), value(answer, "text"),
                Boolean.TRUE.equals(answer.get("skip")), run, createdAt, parseStringMap(rs.getString("turn_need_state_json")));
    }

    private Map<?, ?> readAnswer(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try { return objectMapper.readValue(json, Map.class); } catch (JsonProcessingException e) { return Map.of(); }
    }
    private String value(Map<?, ?> values, String key) { var value = values.get(key); return value == null ? null : value.toString(); }

    private String clarificationJson(com.yrootlab.onmaru.journey.exploration.ExplorationClarification clarification) throws SQLException {
        if (clarification == null) return null;
        try { return objectMapper.writeValueAsString(clarification); }
        catch (JsonProcessingException e) { throw new SQLException("Failed to serialize clarification", e); }
    }

    private String answerJson(StoredExplorationTurn turn) throws SQLException {
        if (turn.clarificationId() == null) return null;
        try { var answer = new HashMap<String, Object>(); answer.put("clarificationId", turn.clarificationId()); answer.put("slot", turn.slot()); answer.put("optionId", turn.optionId()); answer.put("choiceId", turn.choiceId()); answer.put("text", turn.text()); answer.put("skip", turn.skip()); return objectMapper.writeValueAsString(answer); }
        catch (JsonProcessingException e) { throw new SQLException("Failed to serialize clarification answer", e); }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> parsePlaceReasons(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            var reasons = new java.util.LinkedHashMap<String, String>();
            var root = objectMapper.readTree(json);
            if (root.isObject()) {
                for (var entry : root.properties()) {
                    if (entry.getValue().isTextual() && !entry.getValue().asText().isBlank()) {
                        reasons.put(entry.getKey(), entry.getValue().asText());
                    }
                }
            }
            return Map.copyOf(reasons);
        } catch (JsonProcessingException ignored) {
            return Map.of();
        }
    }

    private List<String> parseOrderedRefs(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            var refs = new ArrayList<String>();
            for (JsonNode item : objectMapper.readTree(json)) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    refs.add(item.asText());
                }
            }
            return List.copyOf(refs);
        } catch (JsonProcessingException ignored) {
            return List.of();
        }
    }

    private TurnResponse parseTurnResponse(
            String json,
            UUID runId,
            String runStatus,
            String runOutcome,
            String runErrorCode,
            String runDegradedReason,
            String runClarification) {
        if (json != null && !json.isBlank()) {
            try {
                var root=objectMapper.readTree(json);
                var grounding=parseGrounding(root.get("grounding"));
                if(root instanceof com.fasterxml.jackson.databind.node.ObjectNode object)object.remove("grounding");
                var response=objectMapper.treeToValue(root,TurnResponse.class);
                return new TurnResponse(response.status(),response.outcome(),response.summary(),response.board(),response.proposal(),response.clarification(),response.error(),grounding);
            } catch (JsonProcessingException ignored) {
            }
        }
        if ("COMPLETED".equals(runStatus)) {
            var clarification = parseClarification(runClarification);
            return TurnResponse.completed(runOutcome, null, null, null, clarification == null ? null
                    : clarificationMap(clarification));
        }
        if ("FAILED".equals(runStatus)) {
            String code = runErrorCode != null
                    ? runErrorCode
                    : (runDegradedReason != null ? runDegradedReason : "AI_SERVICE_UNAVAILABLE");
            if (runId != null) {
                return TurnResponse.failed(Map.of("code", code, "requestId", "run-" + runId));
            }
            return TurnResponse.failed(Map.of("code", code));
        }
        if ("CANCELLED".equals(runStatus)) {
            return TurnResponse.cancelled();
        }
        return TurnResponse.pending();
    }

    private static Map<String, Object> clarificationMap(ExplorationClarification clarification) {
        var result = new java.util.LinkedHashMap<String, Object>();
        result.put("id", clarification.id());
        result.put("reason", clarification.reason());
        result.put("question", clarification.question());
        result.put("choices", List.of());
        result.put("allowFreeText", clarification.allowFreeText());
        result.put("slot", clarification.slot());
        result.put("preface", clarification.preface());
        result.put("options", clarification.options().stream()
                .map(option -> Map.of("id", option.id(), "label", option.label())).toList());
        result.put("allowSkip", clarification.allowSkip());
        result.put("round", clarification.round());
        result.put("maxRounds", clarification.maxRounds());
        return result;
    }

    private com.yrootlab.onmaru.journey.exploration.GroundingDetails parseGrounding(JsonNode value) {
        if(value==null||value.isNull())return com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported();
        try{return objectMapper.treeToValue(value,com.yrootlab.onmaru.journey.exploration.GroundingDetails.class);}
        catch(JsonProcessingException|IllegalArgumentException invalidMetadata){return com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported();}
    }

    private static String encodeCursor(Instant instant) {
        return Base64.getUrlEncoder().encodeToString(instant.toString().getBytes());
    }

    private static Instant decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            var decoded = new String(Base64.getUrlDecoder().decode(cursor));
            return Instant.parse(decoded);
        } catch (Exception exception) {
            return null;
        }
    }

    private static final int TITLE_MAX_CODE_POINTS = 32;

    private static final java.util.regex.Pattern REQUEST_TAIL = java.util.regex.Pattern.compile(
            "\\s*(?:좀\\s*)?(?:추천|소개|알려|찾아|골라|보여|짜|만들어|정리|안내)\\s*(?:해|하여|해서)?\\s*"
                    + "(?:줘|줘요|줘라|주라|주세요|줄래|줄래요|줄\\s*수\\s*있어|줄\\s*수\\s*있나요|주실래요|줄\\s*수\\s*있을까)?"
                    + "\\s*(?:요)?[\\s?!.~]*$");
    private static final java.util.regex.Pattern QUESTION_TAIL = java.util.regex.Pattern.compile(
            "\\s*(?:어디\\s*(?:야|예요|에요|가\\s*좋아|가\\s*있어)|있을까(?:요)?|있어|있나요|어때(?:요)?|뭐가\\s*좋아|가고\\s*싶어)[\\s?!.~]*$");

    /**
     * Conversation title from the user's own question, phrased as a topic rather than a request:
     * "분위기 좋은 한옥 마을 서울쪽 추천해줘" becomes "분위기 좋은 한옥 마을 서울쪽". Applied on read, so
     * existing conversations are renamed too. Legacy generic titles fall back to the query.
     */
    static String displayTitle(String stored, String queryPreview) {
        boolean generic = stored == null || stored.isBlank() || "여정 탐색".equals(stored)
                || stored.matches("(?i)kr-[0-9a-z-]+ 여행");
        // 생성 시점에 이미 잘려 저장된 제목("…")은 원래 질문으로 다시 만든다.
        boolean truncated = !generic && stored.endsWith("…") && queryPreview != null && !queryPreview.isBlank();
        String source = generic || truncated ? queryPreview : stored;
        if (source == null || source.isBlank()) return "여정 탐색";
        String text = naturalTitle(source.strip().replaceAll("\\s+", " "));
        if (text.codePointCount(0, text.length()) <= TITLE_MAX_CODE_POINTS) return text;
        String cut = text.substring(0, text.offsetByCodePoints(0, TITLE_MAX_CODE_POINTS));
        int space = cut.lastIndexOf(' ');
        // 단어 중간에서 자르지 않는다.
        if (space > cut.length() / 2) cut = cut.substring(0, space);
        return cut.strip() + "…";
    }

    private static final java.util.regex.Pattern INNER_REQUEST = java.util.regex.Pattern.compile(
            "\\s*(?:추천|알려|찾아|골라)\\s*(?:해)?\\s*(?:줘|주세요|주라|줘라)(?:[.!,~]+|\\s+(?=\\S))\\s*");

    static String naturalTitle(String text) {
        String trimmed = INNER_REQUEST.matcher(text).replaceAll(" ").strip();
        trimmed = REQUEST_TAIL.matcher(trimmed).replaceFirst("");
        trimmed = QUESTION_TAIL.matcher(trimmed).replaceFirst("");
        trimmed = trimmed.replaceAll("[\\s?!.~]+$", "").replaceAll("(?<=[가-힣]{2})(?:을|를|으로|은|는)$", "").strip();
        return trimmed.codePointCount(0, trimmed.length()) >= 2 ? trimmed : text;
    }
}
