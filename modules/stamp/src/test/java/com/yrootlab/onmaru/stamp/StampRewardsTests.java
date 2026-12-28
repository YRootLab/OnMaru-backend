package com.yrootlab.onmaru.stamp;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StampRewardsTests {
    private final UUID member = UUID.randomUUID();
    private final Instant beforeMidnight = Instant.parse("2026-12-28T14:59:59Z");
    private final LocalStampRewards rewards = new LocalStampRewards((id, lat, lon) -> Optional.empty());

    @Test
    void creditsDatesNotStreaksAndDoesNotResetUnclaimedRewards() {
        rewards.credit(member, beforeMidnight);
        rewards.credit(member, beforeMidnight.minusSeconds(1));
        rewards.credit(member, beforeMidnight.plusSeconds(1));
        assertThat(rewards.progress(member, beforeMidnight).visitDays()).isEqualTo(2);
        for (int i = 3; i <= 120; i++) {
            var now = beforeMidnight.plus(i * 2L, ChronoUnit.DAYS);
            rewards.credit(member, now);
            for (var gift : rewards.progress(member, now).rewards()) {
                assertThat(gift.state()).isEqualTo(i < gift.requiredDays() ? "LOCKED" : "AVAILABLE");
            }
        }
        assertThatThrownBy(() -> rewards.change(member, StampRewards.Change.claim("travel_postcard", true),
                beforeMidnight)).hasMessage("SLOT_MISMATCH");
        assertThat(rewards.change(member, StampRewards.Change.claim("travel_postcard", false), beforeMidnight)
                .progress().gift("travel_postcard").state()).isEqualTo("CLAIMED");
        assertThat(rewards.change(member, StampRewards.Change.claim("hanok_cover", true), beforeMidnight)
                .progress().gift("hanok_cover").equipped()).isTrue();
        assertThat(rewards.progress(UUID.randomUUID(), beforeMidnight).visitDays()).isZero();
    }

    @Test
    void elapsedTimeAndContinuousPositionsAreBothRequired() {
        var session = UUID.randomUUID();
        var now = beforeMidnight;
        rewards.listen(member, session, "story", 0, 100, now);
        assertThatThrownBy(() -> rewards.listen(member, session, "story", 90, 100, now.plusSeconds(100)))
                .hasMessage("PLAYBACK_RESTART");
        for (int pos = 10; pos <= 90; pos += 10) {
            var result = rewards.listen(member, session, "story", pos, 100, now.plusSeconds(pos));
            assertThat(result.completed()).isEqualTo(pos == 90);
        }
        rewards.listen(member, session, "story", 90, 100, now.plusSeconds(100000));
        assertThat(rewards.progress(member, now).visitDays()).isOne();
    }
}
