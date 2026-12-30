package com.yrootlab.onmaru.admin.users;

import java.time.Instant;
import java.util.UUID;

public record AdminMember(UUID id, String status, Instant createdAt, long reviewCount,
                          String nickname, String providers, Instant lastSeenAt, long reportCount) {
    public AdminMember(UUID id, String status, Instant createdAt, long reviewCount) {
        this(id, status, createdAt, reviewCount, null, null, null, 0);
    }
}
