package com.yrootlab.onmaru.persistence.journey.worker;

import com.yrootlab.onmaru.journey.worker.JourneyTransactionContext;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;

/** Bridges the operations-owned caller connection scope into the journey port without opening a connection. */
public final class JourneyTransactionContexts {
    private JourneyTransactionContexts() {}
    public static JourneyTransactionContext from(ConnectionScope scope) {
        return scope::execute;
    }
}
