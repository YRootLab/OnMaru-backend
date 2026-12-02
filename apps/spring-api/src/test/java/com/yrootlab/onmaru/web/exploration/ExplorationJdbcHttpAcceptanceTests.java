package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.testing.transaction.JdbcHttpAcceptanceFixtureConfiguration;
import com.yrootlab.onmaru.testing.transaction.SharedTransactionFixtureConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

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
    @Test
    void jdbcHttpFixtureLoads() {
        assertThat(true).isTrue();
    }
}
