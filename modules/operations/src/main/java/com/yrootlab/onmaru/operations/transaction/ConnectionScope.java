package com.yrootlab.onmaru.operations.transaction;

import java.sql.Connection;
import java.util.function.Function;

/** Phase-1 transaction seam; adapters may execute on the supplied connection without changing public APIs. */
@FunctionalInterface
public interface ConnectionScope {
    <T> T execute(Function<Connection, T> work);
    default void afterCommit(Runnable callback) { callback.run(); }
}
