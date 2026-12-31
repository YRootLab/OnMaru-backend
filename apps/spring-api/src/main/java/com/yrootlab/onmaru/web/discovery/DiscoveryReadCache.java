package com.yrootlab.onmaru.web.discovery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Short-TTL, bounded, single-flight cache for anonymous public discovery raw DTO reads. */
final class DiscoveryReadCache<K, V> {
    private record Entry<V>(V value, Instant expiresAt, Instant storedAt) {}

    private final Clock clock;
    private final Duration ttl;
    private final int maxEntries;
    private final ConcurrentHashMap<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<K, CompletableFuture<V>> inFlight = new ConcurrentHashMap<>();

    DiscoveryReadCache(Clock clock, Duration ttl, int maxEntries) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        if (ttl.isNegative() || ttl.isZero()) throw new IllegalArgumentException("ttl must be positive");
        if (maxEntries < 1) throw new IllegalArgumentException("maxEntries must be >= 1");
        this.maxEntries = maxEntries;
    }

    V getOrLoad(K key, Supplier<V> loader) {
        Instant now = clock.instant();
        Entry<V> cached = entries.get(key);
        if (cached != null) {
            if (now.isBefore(cached.expiresAt())) {
                return cached.value();
            }
            entries.remove(key, cached);
        }

        CompletableFuture<V> created = new CompletableFuture<>();
        CompletableFuture<V> existing = inFlight.putIfAbsent(key, created);
        if (existing != null) {
            return await(existing);
        }

        try {
            Instant checkNow = clock.instant();
            Entry<V> rechecked = entries.get(key);
            if (rechecked != null && checkNow.isBefore(rechecked.expiresAt())) {
                created.complete(rechecked.value());
                return rechecked.value();
            }
            V loaded = loader.get();
            if (loaded != null) {
                Instant loadedAt = clock.instant();
                putBounded(key, new Entry<>(loaded, loadedAt.plus(ttl), loadedAt), loadedAt);
            }
            created.complete(loaded);
            return loaded;
        } catch (Throwable failure) {
            created.completeExceptionally(failure);
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
            throw new RuntimeException(failure);
        } finally {
            inFlight.remove(key, created);
        }
    }

    private void putBounded(K key, Entry<V> entry, Instant now) {
        entries.put(key, entry);
        if (entries.size() <= maxEntries) return;
        entries.entrySet().removeIf(e -> !now.isBefore(e.getValue().expiresAt()));
        while (entries.size() > maxEntries) {
            K oldestKey = entries.entrySet().stream()
                    .min(Comparator.comparing(e -> e.getValue().storedAt()))
                    .map(Map.Entry::getKey)
                    .orElse(null);
            if (oldestKey == null) break;
            entries.remove(oldestKey);
        }
    }

    private static <V> V await(CompletableFuture<V> future) {
        try {
            return future.join();
        } catch (CompletionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw failure;
        }
    }
}
