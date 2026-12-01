package com.yrootlab.onmaru.operations.credit;

import java.time.LocalDate;
import java.util.UUID;

/** Nullable additive projection for polling envelopes; legacy snapshots remain unchanged. */
public record CreditProjection(UUID runId, Integer remainingMonthlyCredits,
                               LocalDate period, LocalDate nextResetDate) {}
