package com.yrootlab.onmaru.persistence.stamp;

import com.yrootlab.onmaru.persistence.jdbc.JdbcTransactionRunner;
import com.yrootlab.onmaru.stamp.StampRewards;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class JdbcStampRewards implements StampRewards {
    private final JdbcTransactionRunner transactions;

    public JdbcStampRewards(JdbcTransactionRunner transactions) {
        this.transactions = transactions;
    }

    private interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private <T> T execute(UUID lockMember, Work<T> work) {
        return transactions.execute(c -> {
            try {
                if (lockMember != null) {
                    try (var p = c.prepareStatement("SELECT id FROM onmaru.identity_members WHERE id=? FOR UPDATE")) {
                        p.setObject(1, lockMember);
                        try (var rs = p.executeQuery()) {
                            if (!rs.next()) throw new Failure(401, "AUTH_REQUIRED");
                        }
                    }
                }
                return work.run(c);
            } catch (SQLException ex) {
                throw new IllegalStateException("Stamp reward operation failed", ex);
            }
        });
    }

    @Override
    public Eligibility eligibility(List<String> ids) {
        return execute(null, c -> {
            var items = new ArrayList<Candidate>();
            try (var p = c.prepareStatement("""
                    SELECT input.id, mapping.place_id, candidate.code,
                      ARRAY(SELECT DISTINCT r.stamp_code FROM onmaru.stamp_region_rules r
                        JOIN onmaru.stamp_definitions d ON d.code=r.stamp_code AND d.active
                        WHERE candidate.code=r.region_code OR starts_with(candidate.code,r.region_code||'-')
                        ORDER BY r.stamp_code)
                    FROM unnest(?::text[]) WITH ORDINALITY AS input(id,idx)
                    LEFT JOIN onmaru.catalog_place_public_ids mapping ON mapping.public_id=input.id
                    LEFT JOIN LATERAL (
                        SELECT region.code FROM onmaru.catalog_place_versions v
                        JOIN onmaru.catalog_active_datasets a ON a.revision_id=v.revision_id
                        JOIN onmaru.catalog_regions region ON region.id=v.region_id
                        WHERE v.place_id=mapping.place_id AND v.status='ACTIVE'
                          AND v.category IN ('HANOK','HANOK_STAY','HANOK_CAFE','HANOK_EXPERIENCE')
                          AND v.location IS NOT NULL
                        ORDER BY a.activated_at DESC LIMIT 1
                    ) candidate ON true ORDER BY input.idx
                    """)) {
                p.setArray(1, c.createArrayOf("text", ids.toArray()));
                try (var r = p.executeQuery()) {
                    while (r.next()) {
                        boolean eligible = r.getString(3) != null;
                        items.add(new Candidate(r.getString(1), eligible, List.of((String[]) r.getArray(4).getArray()),
                                eligible ? "ELIGIBLE" : r.getObject(2) == null ? "NOT_FOUND" : "NOT_ELIGIBLE"));
                    }
                }
            }
            return new Eligibility(List.copyOf(items));
        });
    }

    @Override
    public Progress progress(UUID member, Instant now) {
        return execute(null, c -> read(c, member, now));
    }

    private Progress read(Connection c, UUID member, Instant now) throws SQLException {
        try (var p = c.prepareStatement("""
                WITH totals AS (
                  SELECT count(*) AS days, bool_or(activity_date=?) AS today
                  FROM onmaru.stamp_activity_days WHERE member_id=?
                )
                SELECT days,today,d.code,d.slot,d.days_required,r.claimed_at,e.code IS NOT NULL
                FROM totals CROSS JOIN onmaru.stamp_reward_definitions d
                LEFT JOIN onmaru.stamp_reward_claims r ON r.code=d.code AND r.member_id=?
                LEFT JOIN onmaru.stamp_reward_equipment e ON e.member_id=r.member_id AND e.code=r.code
                ORDER BY d.days_required
                """)) {
            p.setObject(1, now.atZone(KOREA).toLocalDate());
            p.setObject(2, member);
            p.setObject(3, member);
            try (var r = p.executeQuery()) {
                int days = 0;
                boolean today = false;
                var gifts = new ArrayList<Gift>();
                while (r.next()) {
                    days = r.getInt(1);
                    today = r.getBoolean(2);
                    var at = r.getTimestamp(6);
                    gifts.add(Gift.of(r.getString(3), r.getString(4), r.getInt(5), days,
                            at == null ? null : at.toInstant(), r.getBoolean(7)));
                }
                return new Progress(days, today, List.copyOf(gifts));
            }
        }
    }

    @Override
    public Result change(UUID member, Change change, Instant now) {
        return execute(member, c -> {
            var before = read(c, member, now);
            boolean created = change.validate(before);
            if (created) {
                try (var p = c.prepareStatement("""
                        INSERT INTO onmaru.stamp_reward_claims(member_id,code,claimed_at) VALUES(?,?,?)
                        """)) {
                    p.setObject(1, member);
                    p.setString(2, change.code());
                    p.setTimestamp(3, Timestamp.from(now));
                    p.executeUpdate();
                }
            } else if (change.slot() == null) {
                return new Result(false, before);
            }
            if (change.equip() && change.code() == null) {
                try (var p = c.prepareStatement("DELETE FROM onmaru.stamp_reward_equipment WHERE member_id=? AND slot=?")) {
                    p.setObject(1, member);
                    p.setString(2, change.slot());
                    p.executeUpdate();
                }
            } else if (change.equip()) {
                try (var p = c.prepareStatement("""
                        INSERT INTO onmaru.stamp_reward_equipment(member_id,slot,code,applied_at)
                        VALUES (?,?,?,?) ON CONFLICT (member_id,slot)
                        DO UPDATE SET code=excluded.code, applied_at=excluded.applied_at
                        """)) {
                    p.setObject(1, member);
                    p.setString(2, before.gift(change.code()).slot());
                    p.setString(3, change.code());
                    p.setTimestamp(4, Timestamp.from(now));
                    p.executeUpdate();
                }
            }
            return new Result(created, read(c, member, now));
        });
    }

    @Override
    public Listening listen(UUID member, UUID session, String story, int position, int duration, Instant now) {
        return execute(member, c -> {
            Listening prev = null;
            try (var p = c.prepareStatement("SELECT * FROM onmaru.stamp_listening WHERE member_id=?")) {
                p.setObject(1, member);
                try (var r = p.executeQuery()) {
                    if (r.next()) prev = new Listening(r.getObject("session_id", UUID.class), r.getString("story_id"),
                            r.getInt("position_seconds"), r.getTimestamp("started_at").toInstant(),
                            r.getTimestamp("touched_at").toInstant(), r.getBoolean("completed"));
                }
            }
            var next = Listening.advance(prev, session, story, position, duration, now);
            if (next == prev) return next;
            try (var p = c.prepareStatement("""
                    INSERT INTO onmaru.stamp_listening
                      (member_id,session_id,story_id,position_seconds,started_at,touched_at,completed)
                    VALUES (?,?,?,?,?,?,?) ON CONFLICT (member_id) DO UPDATE SET
                      session_id=excluded.session_id, story_id=excluded.story_id,
                      position_seconds=excluded.position_seconds,started_at=excluded.started_at,
                      touched_at=excluded.touched_at,completed=excluded.completed
                    """)) {
                p.setObject(1, member);
                p.setObject(2, session);
                p.setString(3, story);
                p.setInt(4, position);
                p.setTimestamp(5, Timestamp.from(next.startedAt()));
                p.setTimestamp(6, Timestamp.from(now));
                p.setBoolean(7, next.completed());
                p.executeUpdate();
            }
            if (next.completed()) {
                try (var p = c.prepareStatement("SELECT onmaru.stamp_credit_day(?,'AUDIO_COMPLETE',?,?)")) {
                    p.setObject(1, member);
                    p.setString(2, session.toString());
                    p.setTimestamp(3, Timestamp.from(now));
                    p.execute();
                }
            }
            return next;
        });
    }
}
