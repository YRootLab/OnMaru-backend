package com.yrootlab.onmaru.security.oauth.kakao;

import com.yrootlab.onmaru.identity.oauth.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleOAuthTests {
    @Test
    void exchangesCodeAndUsesStableSubject() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("code_verifier=verifier")))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://openidconnect.googleapis.com/v1/userinfo"))
                .andExpect(header("Authorization", "Bearer token"))
                .andRespond(withSuccess("{\"sub\":\"123\"}", MediaType.APPLICATION_JSON));
        var client = new SocialOAuthClient(SocialOAuthClient.Provider.GOOGLE, builder.build(), "id", "secret", "https://api.example/auth/google/callback", null);
        assertThat(client.authenticate("code", "verifier", "state", "nonce", null).identity())
                .isEqualTo(new ExternalIdentity("GOOGLE", "https://accounts.google.com", "123"));
        server.verify();
    }

    @Test
    void startsWithPkceAndRejectsCancellation() {
        var service = new OAuthLoginService(new InMemoryIdentityStore(), new TokenHasher("test-pepper"), Clock.systemUTC());
        var flow = new OAuthBrowserFlow(service, new OAuthNonceGenerator(), SocialOAuthClient.Provider.GOOGLE.identity,
                "id", "https://api.example/auth/google/callback", SocialOAuthClient.Provider.GOOGLE.authorize,
                "https://example.org", (code, verifier, state, nonce) -> { throw new AssertionError(); });
        var start = flow.start("/ko/planner?days=2", null);
        assertThat(start.getHeaders().getLocation().toString()).startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .contains("scope=openid", "code_challenge_method=S256", "state=").doesNotContain("secret");
        var failure = flow.complete(null, null, "access_denied", null, null);
        assertThat(failure.getHeaders().getLocation().toString()).endsWith("?auth=failed");
        assertThat(failure.getHeaders().get("Set-Cookie")).noneMatch(cookie -> cookie.contains("onmaru-session"));
    }
}
