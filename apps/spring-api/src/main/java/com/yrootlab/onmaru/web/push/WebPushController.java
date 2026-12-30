package com.yrootlab.onmaru.web.push;

import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import java.net.URI;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/me/web-push")
@ConditionalOnProperty(name = "onmaru.push.enabled", havingValue = "true")
final class WebPushController {
    private static final String COOKIE = "__Host-onmaru-session";
    private static final Set<String> HOSTS = Set.of("fcm.googleapis.com",
            "updates.push.services.mozilla.com", "web.push.apple.com");
    private final JdbcTemplate db;
    private final MemberLifecycleService members;
    private final String publicKey;

    WebPushController(DataSource source, MemberLifecycleService members,
                      @Value("${onmaru.push.public-key}") String publicKey) {
        this.db = new JdbcTemplate(source);
        this.members = members;
        this.publicKey = publicKey;
    }

    record Device(String endpoint, String p256dh, String auth) {}

    private UUID member(String cookie) {
        return members.currentMember(cookie).orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED)).id();
    }

    static boolean valid(Device d) {
        try {
            URI uri = URI.create(d.endpoint());
            return d.endpoint().length() <= 1800 && "https".equals(uri.getScheme())
                    && uri.getPort() == -1 && uri.getUserInfo() == null && uri.getFragment() == null
                    && uri.getHost() != null && HOSTS.contains(uri.getHost()) && uri.getPath().length() > 1
                    && d.p256dh() != null && d.p256dh().matches("[A-Za-z0-9_-]{87}")
                    && Base64.getUrlDecoder().decode(d.p256dh())[0] == 4
                    && d.auth() != null && d.auth().matches("[A-Za-z0-9_-]{22}");
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return false;
        }
    }

    @GetMapping
    Map<String,String> configuration(@CookieValue(name=COOKIE, required=false) String cookie) {
        member(cookie);
        return Map.of("publicKey", publicKey);
    }

    @PutMapping
    ResponseEntity<Void> subscribe(@CookieValue(name=COOKIE, required=false) String cookie,
                                   @RequestBody Device device) {
        var owner = member(cookie);
        if (!valid(device)) return ResponseEntity.badRequest().build();
        int changed = db.update("""
            INSERT INTO onmaru.push_devices AS d (member_id,endpoint,p256dh,auth_secret)
            VALUES (?,?,?,?) ON CONFLICT(endpoint) DO UPDATE SET
            p256dh=excluded.p256dh,auth_secret=excluded.auth_secret WHERE d.member_id=excluded.member_id
            """, owner, device.endpoint(), device.p256dh(), device.auth());
        return changed == 1 ? ResponseEntity.noContent().build() : ResponseEntity.status(CONFLICT).build();
    }

    @PostMapping("/unsubscribe")
    ResponseEntity<Void> unsubscribe(@CookieValue(name=COOKIE, required=false) String cookie,
                                     @RequestBody Device device) {
        db.update("DELETE FROM onmaru.push_devices WHERE member_id=? AND endpoint=?",
                member(cookie), device.endpoint());
        return ResponseEntity.noContent().build();
    }
}
