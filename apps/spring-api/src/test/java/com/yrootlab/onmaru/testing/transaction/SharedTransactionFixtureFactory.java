package com.yrootlab.onmaru.testing.transaction;

import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** Factory that makes the explicit fixture usable by focused JDBC/E2E tests without production compatibility paths. */
public final class SharedTransactionFixtureFactory {
    private SharedTransactionFixtureFactory() {}

    public static AnnotationConfigApplicationContext open() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(SharedTransactionFixtureConfiguration.class);
        context.refresh();
        return context;
    }
}
