package com.yrootlab.onmaru.persistence.admin;

import com.yrootlab.onmaru.admin.users.AdminMember;
import com.yrootlab.onmaru.admin.users.AdminMemberStore;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.yrootlab.onmaru.catalog.application.pagination.AdminCursor;
import com.yrootlab.onmaru.catalog.application.pagination.AdminPage;

public final class JdbcAdminMemberStore implements AdminMemberStore {

    private final DataSource dataSource;

    public JdbcAdminMemberStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // JdbcIdentityStore writes the same timestamp for a new member and its first identity.
    @Override
    public List<SignupCount> signupCounts() {
        String sql = """
                WITH signup AS (
                    SELECT m.id, (m.created_at AT TIME ZONE 'Asia/Seoul')::date AS joined,
                           CASE WHEN count(DISTINCT a.provider) = 1 THEN upper(min(a.provider::text))
                                ELSE 'UNKNOWN' END AS provider
                    FROM onmaru.identity_members m
                    LEFT JOIN onmaru.identity_external_accounts a
                      ON a.member_id=m.id AND a.created_at=m.created_at
                    WHERE m.created_at <= now()
                    GROUP BY m.id, m.created_at
                ), days AS (SELECT (now() AT TIME ZONE 'Asia/Seoul')::date AS today)
                SELECT provider, count(*) FILTER (WHERE joined=today) AS daily,
                       count(*) FILTER (WHERE joined>=today-6) AS recent,
                       count(*) FILTER (WHERE joined BETWEEN today-13 AND today-7) AS previous,
                       count(*) AS total
                FROM signup CROSS JOIN days
                WHERE provider IN ('KAKAO','NAVER','GOOGLE','APPLE')
                GROUP BY provider
                """;
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<SignupCount>();
                while (rows.next()) result.add(new SignupCount(rows.getString("provider"), rows.getLong("daily"),
                        rows.getLong("recent"), rows.getLong("previous"), rows.getLong("total")));
                return result;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to read signups", exception);
        }
    }

    @Override
    public List<AdminMember> find(String status, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT member.id, member.status::text, member.created_at, count(review.id) AS review_count
                FROM onmaru.identity_members member
                LEFT JOIN onmaru.community_visit_reviews review ON review.member_id = member.id
                """);
        if (status != null && !status.isBlank()) {
            sql.append(" WHERE member.status::text = ?");
        }
        sql.append(" GROUP BY member.id, member.status, member.created_at ORDER BY member.created_at DESC LIMIT ?");
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql.toString())) {
            int index = 1;
            if (status != null && !status.isBlank()) {
                statement.setString(index++, status.toUpperCase());
            }
            statement.setInt(index, limit);
            try (var result = statement.executeQuery()) {
                List<AdminMember> members = new ArrayList<>();
                while (result.next()) {
                    members.add(new AdminMember(
                            result.getObject("id", java.util.UUID.class),
                            result.getString("status"),
                            result.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                            result.getLong("review_count")));
                }
                return members;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to load admin members", exception);
        }
    }

    @Override
    public AdminPage<AdminMember> findPage(String status, int limit, AdminCursor cursor) {
        String normalizedStatus = status == null || status.isBlank() ? null : status.toUpperCase();
        StringBuilder sql = new StringBuilder("""
                WITH page_members AS (
                    SELECT member.id, member.status::text AS status, member.created_at
                    FROM onmaru.identity_members member
                    WHERE 1=1
                """);
        if (normalizedStatus != null) sql.append(" AND member.status = ?::onmaru.identity_member_status");
        if (cursor != null) sql.append(" AND (member.created_at, member.id) < (?, ?)");
        sql.append(" ORDER BY member.created_at DESC, member.id DESC LIMIT ?)");
        sql.append("""
                 SELECT page_members.id, page_members.status, page_members.created_at,
                        (SELECT count(*) FROM onmaru.community_visit_reviews review
                         WHERE review.member_id = page_members.id AND review.status <> 'DELETED') AS review_count,
                        (SELECT display_name FROM onmaru.identity_member_profiles WHERE member_id = page_members.id) AS nickname,
                        (SELECT string_agg(DISTINCT provider::text, ',' ORDER BY provider::text)
                         FROM onmaru.identity_external_accounts WHERE member_id = page_members.id) AS providers,
                        (SELECT max(last_seen_at) FROM onmaru.identity_sessions WHERE member_id = page_members.id) AS last_seen,
                        (SELECT count(*) FROM onmaru.community_review_reports r
                         JOIN onmaru.community_visit_reviews v ON v.id = r.review_id
                         WHERE v.member_id = page_members.id) AS report_count
                 FROM page_members
                 ORDER BY page_members.created_at DESC, page_members.id DESC
                """);
        try (var connection = dataSource.getConnection()) {
            long totalCount = cursor != null && cursor.totalCount() != null
                    ? cursor.totalCount() : countMembers(connection, normalizedStatus);
            try (var statement = connection.prepareStatement(sql.toString())) {
                int index = 1;
                if (normalizedStatus != null) statement.setString(index++, normalizedStatus);
                if (cursor != null) {
                    statement.setObject(index++, java.time.OffsetDateTime.ofInstant(cursor.timestamp(), java.time.ZoneOffset.UTC));
                    statement.setObject(index++, cursor.id());
                }
                statement.setInt(index, limit + 1);
                try (var result = statement.executeQuery()) {
                    List<AdminMember> members = new ArrayList<>();
                    while (result.next()) {
                        members.add(new AdminMember(result.getObject("id", UUID.class), result.getString("status"),
                                result.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                                result.getLong("review_count"), result.getString("nickname"), result.getString("providers"),
                                java.util.Optional.ofNullable(result.getTimestamp("last_seen")).map(java.sql.Timestamp::toInstant).orElse(null),
                                result.getLong("report_count")));
                    }
                    boolean hasNext = members.size() > limit;
                    return new AdminPage<>(members.subList(0, Math.min(limit, members.size())), hasNext, totalCount);
                }
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to load admin member page", exception);
        }
    }

    private long countMembers(java.sql.Connection connection, String status) throws SQLException {
        String sql = "SELECT count(*) FROM onmaru.identity_members member"
                + (status == null ? "" : " WHERE member.status = ?::onmaru.identity_member_status");
        try (var statement = connection.prepareStatement(sql)) {
            if (status != null) statement.setString(1, status);
            try (var result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}
