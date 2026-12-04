package com.yrootlab.onmaru.web.common.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.function.Supplier;

public final class IdempotencyService {

    private final IdempotencyStorePort storePort;
    private final Clock clock;
    private final ObjectMapper mapper;

    public IdempotencyService(IdempotencyStorePort storePort, Clock clock) {
        this.storePort = storePort;
        this.clock = clock;
        this.mapper = new ObjectMapper().findAndRegisterModules();
    }

    public IdempotentResponse execute(IdempotencyCommand command, Supplier<IdempotentResponse> handler) {
        return storePort.execute(command, clock, handler);
    }

    /** Rehydrates a stored JSON body after JDBC replay; malformed payloads fail closed. */
    public <T> IdempotentResponse execute(
            IdempotencyCommand command, Class<T> bodyType, Supplier<IdempotentResponse> handler) {
        var response = storePort.execute(command, clock, handler);
        if (response.body() == null || bodyType.isInstance(response.body())) {
            return response;
        }
        try {
            return new IdempotentResponse(response.status(), response.headers(),
                    mapper.convertValue(response.body(), bodyType));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Stored idempotency response body is malformed", exception);
        }
    }
}
