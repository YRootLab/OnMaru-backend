package com.yrootlab.onmaru.security.qa;

import com.yrootlab.onmaru.config.secrets.SecretProvider;
import com.yrootlab.onmaru.identity.lifecycle.MemberAccessPolicy;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.identity.oauth.ExternalIdentity;
import com.yrootlab.onmaru.identity.oauth.IdentityStore;
import com.yrootlab.onmaru.identity.oauth.SessionRecord;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.identity.profile.MemberProfileGenerator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.*;

@RestController
@RequestMapping("/api/v1/atelier")
public final class QaLoginController {
    private static final String COOKIE = "__Host-onmaru-session";
    private static final Duration TTL = Duration.ofHours(24);
    private final List<String> ids;
    private final IdentityStore store;
    private final MemberLifecycleService sessions;
    private final MemberAccessPolicy policy;
    private final MemberProfileGenerator profiles;
    private final Clock clock;
    private final SecretProvider secrets;
    private final List<String> hashes;
    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final Map<String, Deque<Long>> attempts = new HashMap<>();

    QaLoginController(IdentityStore store, MemberLifecycleService sessions, MemberAccessPolicy policy,
                      MemberProfileGenerator profiles, Clock clock, SecretProvider secrets,
                      @Value("${onmaru.workspace.accounts:}") String config) {
        this.store = store;
        this.sessions = sessions;
        this.policy = policy;
        this.profiles = profiles;
        this.clock = clock;
        this.secrets = secrets;
        var entries = parse(config);
        ids = List.copyOf(entries.keySet());
        hashes = List.copyOf(entries.values());
    }

    private static Map<String, String> parse(String config) {
        var result = new LinkedHashMap<String, String>();
        try {
            for (String entry : config.split(",", -1)) {
                var parts = entry.split(":", -1);
                if (parts.length != 2 || !parts[0].matches("[a-z0-9]{20}")) return Map.of();
                var hash = new String(Base64.getDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.US_ASCII);
                if (!hash.matches("[$]2[aby][$]12[$][./A-Za-z0-9]{53}") || result.containsValue(hash)
                        || result.putIfAbsent(parts[0], hash) != null) return Map.of();
            }
        } catch (IllegalArgumentException invalid) {
            return Map.of();
        }
        return result.size() == 2 ? result : Map.of();
    }

    public boolean isTester(String memberId) {
        for (String id : ids) {
            if (store.findLinkedMemberId(identity(id)).filter(uuid -> uuid.toString().equals(memberId)).isPresent()) return true;
        }
        return false;
    }

    private static ExternalIdentity identity(String id) {
        return new ExternalIdentity("ONMARU_QA", "urn:onmaru:qa", id);
    }

    private static ResponseEntity.BodyBuilder response(int status) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore());
    }

    @GetMapping("/session")
    public ResponseEntity<?> status(@CookieValue(name = COOKIE, required = false) String token) {
        if (hashes.isEmpty()) return response(404).build();
        var member = sessions.currentMember(token);
        if (member.isEmpty()) return response(200).body(Map.of("state", "guest"));
        for (String id : ids) {
            if (store.findLinkedMemberId(identity(id)).filter(member.get().id()::equals).isPresent()) {
                return response(200).body(Map.of("state", "qa", "id", id));
            }
        }
        return response(200).body(Map.of("state", "member"));
    }

    // One bounded bucket per fixed account and one shared bucket for unknown IDs.
    private synchronized boolean admit(String bucket) {
        long now = clock.millis();
        var times = attempts.computeIfAbsent(bucket, ignored -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst() <= now - 300_000) times.removeFirst();
        if (times.size() >= 5) return false;
        times.addLast(now);
        return true;
    }

    public record Credentials(String id, String password) {
        @Override public String toString() { return "Credentials[redacted]"; }
    }

    @PostMapping(value = "/login", consumes = "application/json")
    public ResponseEntity<?> login(@RequestBody Credentials input,
                                    @CookieValue(name = COOKIE, required = false) String token) {
        if (hashes.isEmpty()) return response(404).build();
        if (sessions.currentMember(token).isPresent()) return response(409).build();
        int index = input.id() == null ? -1 : ids.indexOf(input.id());
        if (!admit(index < 0 ? "unknown" : input.id())) return response(429).build();
        if (input.password() == null || !input.password().matches("[!-~]{16,64}")
                || !bcrypt.matches(input.password(), hashes.get(Math.max(0, index))) || index < 0) {
            return response(401).build();
        }
        var now = clock.instant();
        var account = identity(input.id());
        var existing = store.findLinkedMemberId(account);
        if (existing.isPresent() && !policy.allows(existing.get(), now)) return response(403).build();
        var member = store.linkExternalIdentity(account, profiles::generate, now);
        if (!policy.allows(member, now)) return response(403).build();
        var bytes = new byte[32];
        random.nextBytes(bytes);
        var raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var hasher = new TokenHasher(secrets.get("oauth.client-secret").current());
        store.saveSession(new SessionRecord(hasher.hash(raw), member, now, now, now.plus(TTL)));
        var cookie = ResponseCookie.from(COOKIE, raw).secure(true).httpOnly(true)
                .sameSite("None").path("/").maxAge(TTL).build();
        return response(204).header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }
}
