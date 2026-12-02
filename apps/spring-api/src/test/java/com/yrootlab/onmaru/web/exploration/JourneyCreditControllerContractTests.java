package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.identity.oauth.InMemoryIdentityStore;
import com.yrootlab.onmaru.identity.oauth.SessionRecord;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = OnMaruApplication.class, properties = "onmaru.secrets.source=fake")
@AutoConfigureMockMvc
@Import(JourneyCreditControllerContractTests.CreditFixture.class)
class JourneyCreditControllerContractTests {
    @Autowired MockMvc mockMvc;
    @Autowired InMemoryIdentityStore identities;
    private final TokenHasher hasher = new TokenHasher("fake-oauth-client-secret-current");
    private String session;

    @BeforeEach
    void setUp() {
        identities.clear();
        session = "credit-session";
        var member = identities.createMember(Instant.parse("2026-12-02T00:00:00Z"));
        identities.saveSession(new SessionRecord(hasher.hash(session), member,
                Instant.now(), Instant.now(), Instant.now().plusSeconds(3600)));
    }

    @Test
    void memberBalanceIsNoStoreAndHasMonthlyProjection() throws Exception {
        mockMvc.perform(get("/api/v1/me/journey-credits")
                        .cookie(new Cookie("__Host-onmaru-session", session)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.period").value("2026-12-01"))
                .andExpect(jsonPath("$.remainingMonthlyCredits").value(17))
                .andExpect(jsonPath("$.nextResetDate").value("2027-01-01"));
    }

    @Test
    void guestOrInvalidSessionIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/me/journey-credits"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/journey-credits")
                        .cookie(new Cookie("__Host-onmaru-session", "invalid")))
                .andExpect(status().isUnauthorized());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class CreditFixture {
        @Bean
        MonthlyCreditLedger journeyCreditLedger() {
            return new MonthlyCreditLedger() {
                public Reservation reserve(String m, String r, String k) { throw new UnsupportedOperationException(); }
                public Settlement settle(UUID id, boolean returned) { throw new UnsupportedOperationException(); }
                public Balance balance(String member) { return new Balance(member, LocalDate.of(2026,12,1), 17, LocalDate.of(2027,1,1)); }
            };
        }
    }
}
