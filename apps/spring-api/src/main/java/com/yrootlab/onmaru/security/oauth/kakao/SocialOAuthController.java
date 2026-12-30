package com.yrootlab.onmaru.security.oauth.kakao;

import com.yrootlab.onmaru.identity.oauth.OAuthLoginService;
import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import com.yrootlab.onmaru.security.oauth.kakao.SocialOAuthClient.Provider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
final class SocialOAuthController {
    private final Map<String, OAuthBrowserFlow> flows = new HashMap<>();
    private final Map<String, Runnable> revocations = new HashMap<>();

    SocialOAuthController(OAuthLoginService service, KakaoOAuthProperties frontend, OAuthNonceGenerator generator,
                          Environment env, Clock clock, ObjectProvider<JdbcIdentityStore> stores) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        var http = RestClient.builder().requestFactory(factory).build();
        for (var provider : Provider.values()) {
            var name = provider.name().toLowerCase(Locale.ROOT);
            var prefix = "onmaru.oauth." + name + ".";
            if (!env.getProperty(prefix + "enabled", Boolean.class, false)) continue;
            var vault = new GrantVault(stores.getObject(), required(env, "onmaru.oauth.grantkey"));
            var id = required(env, prefix + "clientid");
            var redirect = required(env, prefix + "redirecturi");
            var apple = provider == Provider.APPLE ? new AppleIdentity(id, required(env, prefix + "teamid"),
                    required(env, prefix + "keyid"), required(env, prefix + "privatekey"), clock) : null;
            var secret = apple == null ? required(env, prefix + "clientsecret") : null;
            var client = new SocialOAuthClient(provider, http, id, secret, redirect, apple);
            flows.put(name, new OAuthBrowserFlow(service, generator, provider.identity, id, redirect, provider.authorize,
                    frontend.getFrontendBaseUrl(), (code, verifier, state, nonce) ->
                            client.authenticate(code, verifier, state, nonce, vault)));
            revocations.put(name, () -> vault.drain(provider.name(), client::revoke));
        }
    }

    private static String required(Environment env, String name) {
        var value = env.getRequiredProperty(name);
        if (value.isBlank()) throw new IllegalArgumentException("Missing " + name);
        return value;
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 15000)
    void revokeDeletedAccounts() {
        revocations.values().forEach(Runnable::run);
    }

    private OAuthBrowserFlow flow(String provider) {
        var flow = flows.get(provider);
        if (flow == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return flow;
    }

    @GetMapping("/auth/{provider:google|naver|apple}/login")
    ResponseEntity<Void> startLogin(@PathVariable String provider,
                                    @RequestParam(defaultValue = "/discover") String returnTo,
                                    @RequestParam(required = false) UUID explorationId) {
        return flow(provider).start(returnTo, explorationId);
    }

    @GetMapping("/auth/{provider:google|naver|apple}/callback")
    ResponseEntity<Void> completeLogin(@PathVariable String provider,
            @RequestParam(required = false) String code, @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @CookieValue(name = "__Host-onmaru-oauth-nonce", required = false) String nonce,
            @CookieValue(name = "__Host-onmaru-oauth-verifier", required = false) String verifier) {
        return flow(provider).complete(code, state, error, nonce, verifier);
    }
}
