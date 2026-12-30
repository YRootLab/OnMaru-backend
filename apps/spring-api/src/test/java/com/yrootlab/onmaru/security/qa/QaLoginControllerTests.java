package com.yrootlab.onmaru.security.qa;

import com.yrootlab.onmaru.config.secrets.SecretBundle;
import com.yrootlab.onmaru.identity.lifecycle.MemberAccessPolicy;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.identity.oauth.InMemoryIdentityStore;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.identity.profile.MemberProfileGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

class QaLoginControllerTests {
    private final InMemoryIdentityStore store = new InMemoryIdentityStore();
    private final Clock clock = Clock.systemUTC();
    private final MemberLifecycleService sessions = new MemberLifecycleService(store, new TokenHasher("unit"), clock);

    private QaLoginController controller(String config) {
        return new QaLoginController(store, sessions, MemberAccessPolicy.allowAll(), new MemberProfileGenerator(),
                clock, name -> new SecretBundle(name, "unit", Optional.empty()), config);
    }

    @Test void disabledUnlessAllFiveConfigured() {
        for (var config : List.of("", "bad", "a,b,c,d,e")) {
            assertEquals(404, controller(config).status(null).getStatusCode().value());
        }
    }

    @Test void sessionsAreSeparateAndOnlyIssuedForValidCredentials() {
        var passwords = IntStream.range(0, 5).mapToObj(i -> UUID.randomUUID().toString()).toList();
        var encoder = new BCryptPasswordEncoder(12);
        var api = controller(passwords.stream().map(encoder::encode)
                .map(hash -> Base64.getEncoder().encodeToString(hash.getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
                .collect(Collectors.joining(",")));
        var ids = new HashSet<UUID>();
        for (int i = 0; i < 5; i++) {
            String id = "qa0" + (i + 1);
            var credentials = new QaLoginController.Credentials(id, passwords.get(i));
            var response = api.login(credentials, null);
            assertEquals(204, response.getStatusCode().value());
            var cookie = response.getHeaders().getFirst("Set-Cookie");
            assertTrue(cookie.contains("HttpOnly") && cookie.contains("Secure") && cookie.contains("Max-Age=86400"));
            var token = cookie.split(";")[0].split("=")[1];
            assertTrue(ids.add(sessions.currentMember(token).orElseThrow().id()));
            assertEquals(Map.of("state","qa","id",id), api.status(token).getBody());
            assertEquals(409, api.login(credentials, token).getStatusCode().value());
            sessions.logout(token);
            assertTrue(sessions.currentMember(token).isEmpty());
        }
        assertEquals(401, api.login(new QaLoginController.Credentials("qa06", passwords.get(0)), null).getStatusCode().value());
        assertEquals(401, api.login(new QaLoginController.Credentials("qa01", passwords.get(1)), null).getStatusCode().value());
        for (int i=0; i<4; i++) api.login(new QaLoginController.Credentials("qa01", ""), null);
        assertEquals(429, api.login(new QaLoginController.Credentials("qa01", passwords.get(0)), null).getStatusCode().value());
    }
}
