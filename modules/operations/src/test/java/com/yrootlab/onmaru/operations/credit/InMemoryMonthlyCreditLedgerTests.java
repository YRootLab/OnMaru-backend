package com.yrootlab.onmaru.operations.credit;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import static org.assertj.core.api.Assertions.*;

class InMemoryMonthlyCreditLedgerTests {
    @Test void assistantResponsesChargeIncludingNoResultsAndIdempotencyIsStable() {
        var ledger = new InMemoryMonthlyCreditLedger(Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC));
        var first = ledger.reserve("m", "r1", "k1");
        assertThat(ledger.reserve("m", "r1", "k1").id()).isEqualTo(first.id());
        assertThat(ledger.settle(first.id(), true).remainingMonthlyCredits()).isEqualTo(19);
        assertThat(ledger.settle(first.id(), true).remainingMonthlyCredits()).isEqualTo(19);
    }

    @Test void failedExecutionReleasesCreditAndKstMonthResets() {
        var december = new InMemoryMonthlyCreditLedger(Clock.fixed(Instant.parse("2026-11-30T15:00:00Z"), ZoneOffset.UTC));
        var reservation = december.reserve("m", "r1", "k1");
        assertThat(december.settle(reservation.id(), false).remainingMonthlyCredits()).isEqualTo(20);
        var january = new InMemoryMonthlyCreditLedger(Clock.fixed(Instant.parse("2026-12-31T15:00:00Z"), ZoneOffset.UTC));
        assertThat(january.balance("m").period()).isEqualTo(java.time.LocalDate.of(2027, 1, 1));
    }
}
