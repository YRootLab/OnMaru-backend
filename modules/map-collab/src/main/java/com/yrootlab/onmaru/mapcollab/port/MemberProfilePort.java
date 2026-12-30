package com.yrootlab.onmaru.mapcollab.port;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface MemberProfilePort {
    record Profile(String displayName, String characterId, String backgroundId) {}

    default Map<UUID, Profile> findProfiles(Set<UUID> memberIds) {
        Map<UUID, Profile> profiles = new java.util.HashMap<>();
        findDisplayNames(memberIds).forEach((id, name) -> profiles.put(id, new Profile(name, null, null)));
        return profiles;
    }

    Map<UUID, String> findDisplayNames(Set<UUID> memberIds);

    default String findDisplayName(UUID memberId) {
        if (memberId == null) {
            return "";
        }
        return findDisplayNames(Set.of(memberId)).getOrDefault(memberId, "사용자");
    }
}
