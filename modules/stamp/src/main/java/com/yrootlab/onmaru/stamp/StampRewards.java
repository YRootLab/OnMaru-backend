package com.yrootlab.onmaru.stamp;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Reward writes are evaluated under a per-member lock. The client never supplies earned days. */
public interface StampRewards {
    ZoneId KOREA = ZoneId.of("Asia/Seoul");

    record Candidate(String placeId, boolean eligible, List<String> regionCodes, String reason) {}
    record Eligibility(List<Candidate> items) {}
    record Gift(String code, String slot, int requiredDays, String state, Instant claimedAt, boolean equipped) {
        public static Gift of(String code, String slot, int days, int earned, Instant claimed, boolean equipped) {
            return new Gift(code, slot, days, claimed != null ? "CLAIMED" : earned >= days ? "AVAILABLE" : "LOCKED",
                    claimed, equipped);
        }
    }

    record Progress(int visitDays, boolean creditedToday, List<Gift> rewards) {
        public Gift gift(String code) {
            return rewards.stream().filter(g -> g.code().equals(code)).findFirst()
                    .orElseThrow(() -> new Failure(404, "NOT_FOUND"));
        }
    }

    record Result(boolean created, Progress progress) {}

    final class Failure extends RuntimeException {
        public final int status;
        public Failure(int status, String code) {
            super(code);
            this.status = status;
        }
    }

    record Change(String code, String slot, boolean equip) {
        public static Change claim(String code, boolean equip) {
            return new Change(Objects.requireNonNull(code), null, equip);
        }

        public static Change select(String slot, String code) {
            return new Change(code, Objects.requireNonNull(slot), true);
        }

        public boolean validate(Progress progress) {
            if (slot == null) {
                var gift = progress.gift(code);
                if (equip && gift.slot().equals("POSTCARD")) throw new Failure(422, "SLOT_MISMATCH");
                if (gift.state().equals("LOCKED")) throw new Failure(409, "REWARD_LOCKED");
                return gift.claimedAt() == null;
            }
            if (!slot.equals("PROFILE") && !slot.equals("COVER")) throw new Failure(422, "SLOT_MISMATCH");
            if (code != null) {
                var gift = progress.gift(code);
                if (!gift.slot().equals(slot)) throw new Failure(422, "SLOT_MISMATCH");
                if (gift.claimedAt() == null) throw new Failure(409, "NOT_CLAIMED");
            }
            return false;
        }
    }

    record Listening(UUID sessionId, String storyId, int positionSeconds, Instant startedAt,
                     Instant touchedAt, boolean completed) {
        public static Listening advance(Listening prev, UUID session, String story, int pos, int duration, Instant now) {
            if (duration <= 0 || pos < 0 || pos > duration) throw new Failure(400, "VALIDATION_ERROR");
            if (prev == null || !prev.sessionId.equals(session) || !prev.storyId.equals(story)) {
                if (pos != 0) throw new Failure(409, "PLAYBACK_RESTART");
                return new Listening(session, story, 0, now, now, false);
            }
            if (prev.completed || pos == prev.positionSeconds) return prev;
            long delta = pos - prev.positionSeconds;
            if (delta < 0 || delta > 30 || Duration.between(prev.touchedAt, now).toMillis() < delta * 1000 - 1000
                    || Duration.between(prev.startedAt, now).toMillis() < pos * 1000L) {
                throw new Failure(409, "PLAYBACK_RESTART");
            }
            return new Listening(session, story, pos, prev.startedAt, now, pos * 10L >= duration * 9L);
        }
    }

    Eligibility eligibility(List<String> ids);
    Progress progress(UUID member, Instant now);
    Progress visit(UUID member, Instant now);
    Result change(UUID member, Change change, Instant now);
    Listening listen(UUID member, UUID session, String story, int position, int duration, Instant now);
}
