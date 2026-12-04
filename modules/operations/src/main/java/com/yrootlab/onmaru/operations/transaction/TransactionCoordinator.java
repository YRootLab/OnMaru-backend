package com.yrootlab.onmaru.operations.transaction;

/** Compatibility-safe port for future shared admission/ledger/queue transactions. */
public interface TransactionCoordinator {
    <T> T inTransaction(java.util.function.Function<ConnectionScope, T> work);
}
