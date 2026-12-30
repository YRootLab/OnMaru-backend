package com.yrootlab.onmaru.web.stamp;

import com.yrootlab.onmaru.audio.query.OdiiStoryNotFoundException;
import com.yrootlab.onmaru.audio.query.OdiiStoryQueryService;
import com.yrootlab.onmaru.audio.query.OdiiStoryUnavailableException;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.security.web.PrivateResponse;
import com.yrootlab.onmaru.stamp.CheckInInputInvalidException;
import com.yrootlab.onmaru.stamp.StampRewards;
import com.yrootlab.onmaru.stamp.StampRewards.Change;
import com.yrootlab.onmaru.stamp.StampRewards.Failure;
import com.yrootlab.onmaru.web.common.idempotency.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Tag(name = "수결첩 활동과 선물")
@RestController
public final class StampRewardController {
    private static final String SESSION = "__Host-onmaru-session";
    private final StampRewards rewards;
    private final MemberLifecycleService members;
    private final IdempotencyService keys;
    private final OdiiStoryQueryService stories;
    private final Clock clock;

    StampRewardController(StampRewards rewards, MemberLifecycleService members, IdempotencyService keys,
                          OdiiStoryQueryService stories, Clock clock) {
        this.rewards = rewards;
        this.members = members;
        this.keys = keys;
        this.stories = stories;
        this.clock = clock;
    }

    @GetMapping("/api/v1/stamps/eligibility")
    @Operation(summary = "인증 가능한 한옥 조회", description = "공개 placeId 1~30개를 쉼표로 구분합니다. 최종 판정은 체크인 시 수행합니다.")
    StampRewards.Eligibility eligibility(@RequestParam(required = false) String placeIds) {
        if (placeIds == null || placeIds.length() > 4829) throw invalid();
        var ids = Arrays.asList(placeIds.split(",", -1));
        if (ids.size() > 30 || ids.stream().distinct().count() != ids.size()
                || ids.stream().anyMatch(id -> id.length() > 160 || !id.matches("p-[a-z0-9]+(-[a-z0-9]+)*"))) {
            throw invalid();
        }
        return rewards.eligibility(ids);
    }

    @PrivateResponse
    @GetMapping("/api/v1/me/stamp-rewards")
    @Operation(summary = "누적 활동일과 내 선물함 조회")
    ResponseEntity<StampRewards.Progress> progress(@CookieValue(name = SESSION, required = false) String session) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rewards.progress(member(session), clock.instant()));
    }

    @PrivateResponse
    @PostMapping("/api/v1/me/stamp-rewards/visit")
    @Operation(summary = "로그인 앱 방문 적립", description = "서버의 한국 날짜별 하루 한 번 적립합니다. 본문은 빈 객체이며 날짜를 지정할 수 없습니다.")
    ResponseEntity<?> visit(@CookieValue(name = SESSION, required = false) String session,
                            @RequestHeader(name = IdempotencyKey.HEADER, required = false) String key,
                            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return write(session, key, body, request, id -> {
            if (!body.isEmpty()) throw invalid();
            return IdempotentResponse.ok(rewards.visit(id, clock.instant()));
        });
    }

    record Claim(boolean equip) {}
    record Selection(@Schema(nullable = true) String code) {}
    record Playback(UUID sessionId, String storyId, int positionSeconds) {}

    @PrivateResponse
    @PostMapping("/api/v1/me/rewards/{code}/claim")
    @Operation(summary = "선물 수령", description = "smile_profile, hanok_cover, travel_postcard. 엽서는 equip=false.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "신규 수령", content = @Content(schema = @Schema(implementation = StampRewards.Progress.class))),
                    @ApiResponse(responseCode = "200", description = "이미 수령", content = @Content(schema = @Schema(implementation = StampRewards.Progress.class)))})
    ResponseEntity<?> claim(@PathVariable String code, @CookieValue(name = SESSION, required = false) String session,
                            @RequestHeader(name = IdempotencyKey.HEADER, required = false) @Parameter(required = true) String key,
                            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(schema = @Schema(implementation = Claim.class)))
                            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return write(session, key, body, request, id -> {
            if (body.size() != 1 || !(body.get("equip") instanceof Boolean equip)) throw invalid();
            var result = rewards.change(id, Change.claim(code, equip), clock.instant());
            return result.created() ? IdempotentResponse.created("/api/v1/me/stamp-rewards", result.progress())
                    : IdempotentResponse.ok(result.progress());
        });
    }

    @PrivateResponse
    @PutMapping("/api/v1/me/stamp-rewards/equipment/{slot}")
    @Operation(summary = "프로필 또는 표지 적용", description = "PROFILE 또는 COVER. code를 명시적으로 null로 보내면 해제합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = StampRewards.Progress.class)))
    ResponseEntity<?> equip(@PathVariable String slot, @CookieValue(name = SESSION, required = false) String session,
                            @RequestHeader(name = IdempotencyKey.HEADER, required = false) @Parameter(required = true) String key,
                            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(schema = @Schema(implementation = Selection.class)))
                            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return write(session, key, body, request, id -> {
            if (!body.keySet().equals(Set.of("code")) || body.get("code") != null && !(body.get("code") instanceof String)) {
                throw invalid();
            }
            return IdempotentResponse.ok(rewards.change(id, Change.select(slot, (String) body.get("code")), clock.instant()).progress());
        });
    }

    @PrivateResponse
    @PutMapping("/api/v1/me/stamp-rewards/listening")
    @Operation(summary = "소리마루 재생 진행 확인", description = "새 세션은 0초에서 시작하고 30초 이하 간격으로 보냅니다. 서버 검증 후 90%에서 적립합니다.")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = StampRewards.Listening.class)))
    ResponseEntity<?> listen(@CookieValue(name = SESSION, required = false) String session,
                             @RequestHeader(name = IdempotencyKey.HEADER, required = false) @Parameter(required = true) String key,
                             @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(schema = @Schema(implementation = Playback.class)))
                             @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return write(session, key, body, request, id -> {
            if (body.size() != 3 || !(body.get("storyId") instanceof String story)
                    || !(body.get("positionSeconds") instanceof Integer pos) || pos < 0
                    || !(body.get("sessionId") instanceof String value) || value.length() != 36) throw invalid();
            UUID playback;
            try {
                playback = UUID.fromString(value);
                if (!playback.toString().equalsIgnoreCase(value)) throw invalid();
            } catch (IllegalArgumentException e) {
                throw invalid();
            }
            try {
                var duration = stories.savedStory(story, Optional.of(id)).durationSeconds();
                if (duration == null || duration <= 0) throw new Failure(422, "DURATION_UNKNOWN");
                return IdempotentResponse.ok(rewards.listen(id, playback, story, pos, duration, clock.instant()));
            } catch (OdiiStoryNotFoundException ex) {
                throw new Failure(404, "NOT_FOUND");
            } catch (OdiiStoryUnavailableException ex) {
                throw new Failure(503, "SERVICE_UNAVAILABLE");
            }
        });
    }

    private UUID member(String token) {
        return members.currentMember(token).orElseThrow(() -> new Failure(401, "AUTH_REQUIRED")).id();
    }

    private CheckInInputInvalidException invalid() {
        return new CheckInInputInvalidException("request");
    }

    private ResponseEntity<?> write(String session, String key, Map<String, Object> body, HttpServletRequest req,
                                    Function<UUID, IdempotentResponse> operation) {
        var id = member(session);
        if (body == null) throw invalid();
        String path = req.getRequestURI();
        var response = keys.execute(new IdempotencyCommand(IdempotencyKey.fromHeader(key).value(), id.toString(),
                req.getMethod(), path, IdempotencyFingerprint.sha256(req.getMethod(), path, id.toString(), body)),
                () -> operation.apply(id));
        var builder = ResponseEntity.status(response.status()).cacheControl(CacheControl.noStore());
        response.headers().forEach(builder::header);
        return builder.body(response.body());
    }
}
