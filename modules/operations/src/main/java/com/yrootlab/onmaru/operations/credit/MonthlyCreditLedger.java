package com.yrootlab.onmaru.operations.credit;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Authority boundary for the monthly journey credit policy.  AI metadata is deliberately
 * not accepted here: only the HTTP execution boundary can decide whether a response was
 * returned and therefore whether a reservation is committed.
 */
public interface MonthlyCreditLedger {
    int MONTHLY_LIMIT = 20;
    ZoneId RESET_ZONE = ZoneId.of("Asia/Seoul");

    Reservation reserve(String memberId, String requestId, String idempotencyKey);

    Settlement settle(UUID reservationId, boolean assistantResponseReturned);

    /** Idempotent lookup used by async workers; implementations must preserve request-key uniqueness. */
    default Settlement settleByRequest(String memberId, String requestId, boolean assistantResponseReturned) {
        throw new UnsupportedOperationException("request settlement lookup is not configured");
    }

    Balance balance(String memberId);

    record Reservation(UUID id, String memberId, LocalDate period, int remainingMonthlyCredits, boolean reused) {
        public Reservation {
            Objects.requireNonNull(id);
            Objects.requireNonNull(memberId);
            Objects.requireNonNull(period);
            if (remainingMonthlyCredits < 0 || remainingMonthlyCredits > MONTHLY_LIMIT) {
                throw new IllegalArgumentException("remainingMonthlyCredits out of range");
            }
        }
    }

    record Settlement(UUID reservationId, boolean charged, int remainingMonthlyCredits) {}

    record Balance(String memberId, LocalDate period, int remainingMonthlyCredits, LocalDate nextResetDate) {}

    static LocalDate period(Clock clock) {
        return LocalDate.now(clock.withZone(RESET_ZONE)).withDayOfMonth(1);
    }
}
