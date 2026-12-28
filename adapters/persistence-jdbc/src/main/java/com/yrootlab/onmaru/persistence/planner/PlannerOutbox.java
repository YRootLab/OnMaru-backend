package com.yrootlab.onmaru.persistence.planner;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Claim and acknowledge in separate short transactions. A failed publish expires automatically. */
public final class PlannerOutbox {
    private static final String CLAIM = sql("claim_outbox.sql");
    private static final String ACK = sql("ack_outbox.sql");
    private final DataSource db;

    public PlannerOutbox(DataSource db) {
        this.db = db;
    }

    public record Change(UUID planId, long revision, UUID opId, UUID actorId, String kind,
                         List<UUID> changedDayIds, boolean metaChanged, Instant createdAt) {}
    public record Lease(Change change, int attempt) {}

    public Optional<Lease> claim() throws SQLException {
        try (var connection = db.getConnection()) {
            requireAutoCommit(connection);
            try (var statement = connection.prepareStatement(CLAIM); var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return Optional.empty();
                }
                var days = rows.getArray("changed_day_ids");
                try {
                    var change = new Change(rows.getObject("plan_id", UUID.class), rows.getLong("revision"),
                            rows.getObject("op_id", UUID.class), rows.getObject("actor_id", UUID.class),
                            rows.getString("kind"), List.of((UUID[]) days.getArray()), rows.getBoolean("meta_changed"),
                            rows.getTimestamp("created_at").toInstant());
                    return Optional.of(new Lease(change, rows.getInt("attempts")));
                } finally {
                    days.free();
                }
            }
        }
    }

    public boolean retry(Lease lease) throws SQLException {
        return complete(lease, """
                UPDATE onmaru.trip_events
                SET next_attempt_at=clock_timestamp()+make_interval(secs=>least(15,1 << least(4,attempts-1)))
                WHERE plan_id=? AND revision=? AND attempts=? AND published_at IS NULL RETURNING revision
                """);
    }

    public boolean acknowledge(Lease lease) throws SQLException {
        return complete(lease, ACK);
    }

    private boolean complete(Lease lease,String sql) throws SQLException {
        try (var connection = db.getConnection()) {
            requireAutoCommit(connection);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setObject(1, lease.change().planId());
                statement.setLong(2, lease.change().revision());
                statement.setInt(3, lease.attempt());
                try (var rows = statement.executeQuery()) {
                    return rows.next();
                }
            }
        }
    }

    private static void requireAutoCommit(Connection connection) throws SQLException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("Planner outbox requires an independent auto-commit connection");
        }
    }

    private static String sql(String file) {
        try (var input = PlannerOutbox.class.getResourceAsStream("/planner/" + file)) {
            if (input == null) {
                throw new IllegalStateException(file);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
