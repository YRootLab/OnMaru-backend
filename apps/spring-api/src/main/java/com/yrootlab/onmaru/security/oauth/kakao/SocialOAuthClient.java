package com.yrootlab.onmaru.security.oauth.kakao;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yrootlab.onmaru.identity.oauth.ExternalIdentity;
import com.yrootlab.onmaru.identity.oauth.OAuthLoginService.VerifiedLogin;
import com.yrootlab.onmaru.identity.oauth.OAuthProvider;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

final class SocialOAuthClient {
    enum Provider {
        GOOGLE("https://accounts.google.com", "/o/oauth2/v2/auth", "https://oauth2.googleapis.com"),
        NAVER("https://nid.naver.com", "/oauth2.0/authorize", "https://nid.naver.com/oauth2.0"),
        APPLE(AppleIdentity.ISSUER, "/auth/authorize", AppleIdentity.ISSUER + "/auth");

        final OAuthProvider identity;
        final String authorize;
        final String api;

        Provider(String issuer, String path, String api) {
            this.identity = new OAuthProvider(name(), issuer);
            this.authorize = issuer + path;
            this.api = api;
        }
    }

    private final Provider provider;
    private final RestClient http;
    private final String id;
    private final String secret;
    private final String redirect;
    private final AppleIdentity apple;

    SocialOAuthClient(Provider provider, RestClient http, String id, String secret, String redirect, AppleIdentity apple) {
        this.provider = provider;
        this.http = http;
        this.id = id;
        this.secret = secret;
        this.redirect = redirect;
        this.apple = apple;
    }

    private LinkedMultiValueMap<String, String> credentials() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", id);
        form.add("client_secret", apple == null ? secret : apple.clientSecret());
        return form;
    }

    VerifiedLogin authenticate(String code, String verifier, String state, String nonce, GrantVault vault) {
        var form = credentials();
        form.add("grant_type", "authorization_code");
        form.add("redirect_uri", redirect);
        form.add("code", code);
        if (provider == Provider.GOOGLE) form.add("code_verifier", verifier);
        if (provider == Provider.NAVER) form.add("state", state);
        var tokens = http.post().uri(provider.api + "/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Tokens.class);
        if (tokens == null || tokens.error() != null || blank(tokens.access())) {
            throw new IllegalStateException("OAuth token exchange failed");
        }
        var subject = switch (provider) {
            case APPLE -> apple.subject(http, tokens.id(), nonce);
            case GOOGLE -> http.get().uri("https://openidconnect.googleapis.com/v1/userinfo")
                    .headers(h -> h.setBearerAuth(tokens.access())).retrieve().body(GoogleUser.class).sub();
            case NAVER -> {
                var user = http.get().uri("https://openapi.naver.com/v1/nid/me")
                        .headers(h -> h.setBearerAuth(tokens.access())).retrieve().body(NaverUser.class);
                if (user == null || !"00".equals(user.resultcode()) || user.response() == null) {
                    throw new IllegalStateException("Naver user lookup failed");
                }
                yield user.response().id();
            }
        };
        if (blank(subject)) throw new IllegalStateException("OAuth subject missing");
        var identity = new ExternalIdentity(provider.name(), provider.identity.issuer(), subject);
        return new VerifiedLogin(identity, member -> vault.save(member, provider.name(), tokens.refresh()));
    }

    void revoke(String refresh) {
        var form = provider == Provider.GOOGLE ? new LinkedMultiValueMap<String, String>() : credentials();
        form.add("token", refresh);
        if (provider != Provider.GOOGLE) form.add("token_type_hint", "refresh_token");
        try {
            var response = http.post().uri(provider.api + "/revoke").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().toBodilessEntity();
            if (response.getStatusCode().value() != 200) throw new IllegalStateException("Revocation failed");
        } catch (org.springframework.web.client.HttpClientErrorException.BadRequest badRequest) {
            if (provider == Provider.GOOGLE) {
                var error = tools.jackson.databind.json.JsonMapper.builder().build()
                        .readTree(badRequest.getResponseBodyAsByteArray()).path("error").asString();
                if ("invalid_token".equals(error)) return;
            }
            throw badRequest;
        }
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }

    private record Tokens(@JsonProperty("access_token") String access, @JsonProperty("refresh_token") String refresh,
                          @JsonProperty("id_token") String id, String error) {}
    private record GoogleUser(String sub) {}
    private record NaverUser(String resultcode, NaverProfile response) {}
    private record NaverProfile(String id) {}
}
