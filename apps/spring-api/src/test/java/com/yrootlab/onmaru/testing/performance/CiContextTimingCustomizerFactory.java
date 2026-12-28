package com.yrootlab.onmaru.testing.performance;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Measures context refresh from TestContext customization through ContextRefreshedEvent. */
public final class CiContextTimingCustomizerFactory implements ContextCustomizerFactory {
    @Override
    public ContextCustomizer createContextCustomizer(
            Class<?> testClass,
            List<org.springframework.test.context.ContextConfigurationAttributes> configAttributes) {
        return new ContextTimingCustomizer();
    }

    private static final class ContextTimingCustomizer implements ContextCustomizer {
        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration mergedConfig) {
            long started = System.nanoTime();
            AtomicBoolean recorded = new AtomicBoolean();
            context.addApplicationListener((ApplicationListener<ContextRefreshedEvent>) event -> {
                if (recorded.compareAndSet(false, true)) {
                    CiLayerEvidence.record("spring_context", "test_context",
                            (System.nanoTime() - started) / 1_000_000, "success");
                }
            });
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ContextTimingCustomizer;
        }

        @Override
        public int hashCode() {
            return ContextTimingCustomizer.class.hashCode();
        }
    }
}
