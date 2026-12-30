package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.journey.saved.place.SavedResourceType;
import com.yrootlab.onmaru.persistence.saved.JdbcSavedOdiiStoryStore;
import com.yrootlab.onmaru.persistence.saved.JdbcSavedPlaceStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcSavedResourcesTests {
    @Test void savesSurviveStoreReplacementAndRepeatedRequests() throws Exception {
        var ds = new DriverManagerDataSource(SharedPostgresFixture.isolatedDatabaseUrl(), "onmaru_test", "onmaru_test");
        var member = UUID.randomUUID();
        new JdbcTemplate(ds).update("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES (?,'ACTIVE',now())", member);
        var now = Instant.parse("2026-12-30T01:00:00Z");
        for (int i = 0; i < 2; i++) {
            new JdbcSavedPlaceStore(ds).save(member, "p-tourapi-123", now.plusSeconds(i), 1);
            new JdbcSavedOdiiStoryStore(ds).save(member, "story-123", now.plusSeconds(i), 1);
        }
        var places = new JdbcSavedPlaceStore(ds);
        var sounds = new JdbcSavedOdiiStoryStore(ds);
        assertThat(places.records(member, SavedResourceType.PLACE)).singleElement().satisfies(r -> assertThat(r.savedAt()).isEqualTo(now));
        assertThat(sounds.records(member, SavedResourceType.ODII_STORY)).singleElement().satisfies(r -> assertThat(r.savedAt()).isEqualTo(now));
        assertThat(sounds.savedBy(UUID.randomUUID(), "story-123")).isFalse();
        places.delete(member, "p-tourapi-123");
        sounds.delete(member, "story-123");
        assertThat(places.savedBy(member, "p-tourapi-123")).isFalse();
        assertThat(sounds.savedBy(member, "story-123")).isFalse();
    }
}
