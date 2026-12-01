package com.yrootlab.onmaru.operations.credit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Deterministic reference implementation used by contract tests; JDBC is the production adapter. */
public final class InMemoryMonthlyCreditLedger implements MonthlyCreditLedger {
    private final Clock clock;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Map<String, Integer> charged = new HashMap<>();

    public InMemoryMonthlyCreditLedger(Clock clock) { this.clock = clock; }

    @Override
    public synchronized Reservation reserve(String memberId, String requestId, String idempotencyKey) {
        if (memberId == null || memberId.isBlank() || requestId == null || requestId.isBlank()
                || idempotencyKey == null || idempotencyKey.isBlank()) throw new IllegalArgumentException("credit key");
        var period = MonthlyCreditLedger.period(clock);
        var key = memberId + "\u0000" + idempotencyKey;
        var existing = entries.get(key);
        if (existing != null && existing.period.equals(period)) {
            return new Reservation(existing.id, memberId, period, remaining(memberId, period), true);
        }
        var count = charged.getOrDefault(memberId + "\u0000" + period, 0);
        var reserved = entries.values().stream().filter(e -> e.memberId.equals(memberId) && e.period.equals(period) && !e.settled).count();
        if (count + reserved >= MONTHLY_LIMIT) throw new CreditLimitExceededException(period);
        var id = UUID.randomUUID();
        entries.put(key, new Entry(id, memberId, period, false));
        return new Reservation(id, memberId, period, MONTHLY_LIMIT - count - (int) reserved - 1, false);
    }

    @Override
    public synchronized Settlement settle(UUID reservationId, boolean assistantResponseReturned) {
        var found = entries.values().stream().filter(e -> e.id.equals(reservationId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown reservation"));
        if (!found.settled) {
            found.settled = true;
            if (assistantResponseReturned) charged.merge(found.memberId + "\u0000" + found.period, 1, Integer::sum);
        }
        var period = MonthlyCreditLedger.period(clock);
        return new Settlement(reservationId, assistantResponseReturned, remaining(found.memberId, period));
    }

    @Override
    public synchronized Balance balance(String memberId) {
        var period = MonthlyCreditLedger.period(clock);
        return new Balance(memberId, period, remaining(memberId, period), period.plusMonths(1));
    }

    private int remaining(String memberId, LocalDate period) { return Math.max(0, MONTHLY_LIMIT - charged.getOrDefault(memberId + "\u0000" + period, 0)); }
    private static final class Entry { final UUID id; final String memberId; final LocalDate period; boolean settled; Entry(UUID id,String memberId,LocalDate period,boolean settled){this.id=id;this.memberId=memberId;this.period=period;this.settled=settled;} }
    public static final class CreditLimitExceededException extends RuntimeException { public CreditLimitExceededException(LocalDate period){super("monthly credit limit exceeded for " + period);} }
}
