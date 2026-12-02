package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.testing.transaction.JdbcHttpAcceptanceFixtureConfiguration;
import com.yrootlab.onmaru.testing.transaction.SharedTransactionFixtureConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore;
import com.yrootlab.onmaru.persistence.web.JdbcIdempotencyStore;
import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyCreditTransactionCoordinator;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

/** Isolated wiring smoke test; request assertions are added once the JDBC actor seed is installed. */
@SpringBootTest(
        classes = OnMaruApplication.class,
        properties = {
                "onmaru.secrets.source=fake",
                "onmaru.journey.exploration.store=jdbc"
        })
@AutoConfigureMockMvc
@Import({SharedTransactionFixtureConfiguration.class, JdbcHttpAcceptanceFixtureConfiguration.class})
class ExplorationJdbcHttpAcceptanceTests {
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JdbcExplorationStore explorationStore;
    @Autowired JdbcIdentityStore identityStore;
    @Autowired JdbcIdempotencyStore jdbcIdempotencyStore;
    @Autowired JdbcJourneyCreditTransactionCoordinator creditCoordinator;

    private final UUID memberId = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final String SESSION = "jdbc-http-session";

    @BeforeEach
    void seedMember() {
        jdbc.update("DELETE FROM onmaru.identity_sessions WHERE member_id = ?", memberId);
        jdbc.update("DELETE FROM onmaru.identity_member_profiles WHERE member_id = ?", memberId);
        jdbc.update("DELETE FROM onmaru.identity_members WHERE id = ?", memberId);
        var now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO onmaru.identity_members (id,status,created_at) VALUES (?,'ACTIVE',?)", memberId, now);
        jdbc.update("INSERT INTO onmaru.identity_member_profiles (member_id,display_name,character_id,background_id,created_at,updated_at) VALUES (?, ?, 'CHARACTER_01','BACKGROUND_01',?,?)", memberId, "JDBC HTTP member", now, now);
        identityStore.saveSession(new com.yrootlab.onmaru.identity.oauth.SessionRecord(
                new com.yrootlab.onmaru.identity.oauth.TokenHasher("fake-oauth-client-secret-current").hash(SESSION), memberId,
                Instant.now(), Instant.now(), Instant.now().plusSeconds(3600)));
    }

    @Test
    void concurrentSameKeyPostUsesJdbcBoundaryAndReturnsEquivalentAcceptedPayload() throws Exception {
        assertThat(explorationStore).isInstanceOf(JdbcExplorationStore.class);
        assertThat(jdbcIdempotencyStore).isInstanceOf(JdbcIdempotencyStore.class);
        var key = UUID.randomUUID().toString();
        var pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> create(key));
            Future<String> second = pool.submit(() -> create(key));
            String a = first.get(30, TimeUnit.SECONDS);
            String b = second.get(30, TimeUnit.SECONDS);
            assertThat(a).isEqualTo(b);
            var ids = jdbc.queryForMap("SELECT e.id AS exploration_id, r.id AS run_id FROM onmaru.discovery_explorations e JOIN onmaru.discovery_runs r ON r.exploration_id=e.id WHERE e.owner_member_id::text=? ORDER BY r.created_at DESC LIMIT 1", memberId.toString());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.discovery_explorations WHERE owner_member_id::text=?", Integer.class, memberId.toString())).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.discovery_runs WHERE id=?", Integer.class, ids.get("run_id"))).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.web_idempotency_receipts WHERE subject_id=? AND idempotency_key=?", Integer.class, "MEMBER:" + memberId, UUID.fromString(key))).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE run_id=? AND settled_at IS NULL", Integer.class, ids.get("run_id"))).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.journey_ai_credit_ledger WHERE member_id::text=? AND idempotency_key=? AND state='RESERVED'", Integer.class, memberId.toString(), key)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM onmaru.journey_queue_intents WHERE member_id=? AND idempotency_key=?", Integer.class, memberId.toString(), key)).isEqualTo(1);
            var ledger = jdbc.queryForObject("SELECT id FROM onmaru.journey_ai_credit_ledger WHERE member_id::text=? AND state='RESERVED'", UUID.class, memberId.toString());
            var admission = jdbc.queryForObject("SELECT id FROM onmaru.operations_admission_reservations WHERE run_id=? AND settled_at IS NULL", UUID.class, ids.get("run_id"));
            jdbc.update("UPDATE onmaru.journey_queue_intents SET run_id=?, state='CONSUMED' WHERE idempotency_key=?", ids.get("run_id"), key);
            creditCoordinator.commit(new com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator.AdmissionCreditReservation(
                    admission, ledger, memberId.toString(), key), true);
            mockMvc.perform(get("/api/v1/explorations/" + ids.get("exploration_id"))
                            .cookie(new Cookie("__Host-onmaru-session", SESSION)))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.credit.runId").value(ids.get("run_id").toString()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.credit.remainingMonthlyCredits").value(19));
        } finally { pool.shutdownNow(); }
    }

    private String create(String key) throws Exception {
        return mockMvc.perform(post("/api/v1/explorations")
                        .cookie(new Cookie("__Host-onmaru-session", SESSION))
                        .cookie(new Cookie("__Host-onmaru-csrf", "csrf-token"))
                        .header("X-CSRF-TOKEN", "csrf-token")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"한옥 여행\",\"locale\":\"ko-KR\",\"regionCode\":\"kr-11-jongno\"}"))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
    }
}
