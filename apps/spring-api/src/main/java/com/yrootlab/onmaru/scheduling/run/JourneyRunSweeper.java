package com.yrootlab.onmaru.scheduling.run;

import com.yrootlab.onmaru.journey.cancellation.JourneyRunCancellationService;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Consumer;

public final class JourneyRunSweeper {

    private final JourneyRunCancellationService cancellationService;
    private final Clock clock;
    private final Consumer<String> onExpiredActorKey;
    private final Consumer<com.yrootlab.onmaru.journey.run.JourneyRunSnapshot> onExpiredRun;

    public JourneyRunSweeper(JourneyRunCancellationService cancellationService, Clock clock) {
        this(cancellationService, clock, actorKey -> { });
    }

    public JourneyRunSweeper(
            JourneyRunCancellationService cancellationService,
            Clock clock,
            Consumer<String> onExpiredActorKey) {
        this(cancellationService, clock, onExpiredActorKey, snapshot -> { });
    }

    public JourneyRunSweeper(JourneyRunCancellationService cancellationService, Clock clock,
            Consumer<String> onExpiredActorKey,
            Consumer<com.yrootlab.onmaru.journey.run.JourneyRunSnapshot> onExpiredRun) {
        this.onExpiredRun = Objects.requireNonNull(onExpiredRun);
        this.cancellationService = Objects.requireNonNull(cancellationService, "cancellationService");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.onExpiredActorKey = Objects.requireNonNull(onExpiredActorKey, "onExpiredActorKey");
    }

    public int sweep() {
        var expired = cancellationService.expireDueRuns(clock.instant());
        expired.forEach(snapshot -> { onExpiredActorKey.accept(snapshot.actorKey()); onExpiredRun.accept(snapshot); });
        return expired.size();
    }
}
