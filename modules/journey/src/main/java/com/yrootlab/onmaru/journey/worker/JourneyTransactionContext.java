package com.yrootlab.onmaru.journey.worker;

import java.sql.Connection;
import java.util.function.Function;

/** Caller-owned transaction handle; adapters must not commit, rollback, or open a connection. */
@FunctionalInterface
public interface JourneyTransactionContext {
    <T> T execute(Function<Connection, T> work);
    default void afterCommit(Runnable callback) { callback.run(); }
}
