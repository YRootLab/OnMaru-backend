package com.yrootlab.onmaru.security.oauth.kakao;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.identity.oauth.*;
import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SocialOAuthTests {
    @Test
    void appleRequiresVerifiedSignatureAudienceAndNonce() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var rsa = new RSAKeyGenerator(2048).keyID("fixture").generate();
        server.expect(requestTo("https://appleid.apple.com/auth/keys"))
                .andRespond(withSuccess(new JWKSet(rsa.toPublicJWK()).toString(), MediaType.APPLICATION_JSON));
        var pair = KeyPairGenerator.getInstance("EC");
        pair.initialize(256);
        var secret = Base64.getEncoder().encodeToString(pair.generateKeyPair().getPrivate().getEncoded());
        var apple = new AppleIdentity("service", "team", "key", secret, Clock.systemUTC());
        assertThat(SignedJWT.parse(apple.clientSecret()).getJWTClaimsSet().getAudience()).containsExactly(AppleIdentity.ISSUER);
        var http = builder.build();
        var claims = new JWTClaimsSet.Builder().issuer(AppleIdentity.ISSUER).audience("service").subject("subject")
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(60))).claim("nonce", "nonce");
        var header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fixture").build();
        var jwt = new SignedJWT(header, claims.build());
        jwt.sign(new RSASSASigner(rsa));
        assertThat(apple.subject(http, jwt.serialize(), "nonce")).isEqualTo("subject");
        assertThatThrownBy(() -> apple.subject(http, jwt.serialize(), "other")).isInstanceOf(IllegalArgumentException.class);
        var wrong = new SignedJWT(header, claims.audience("other").build());
        wrong.sign(new RSASSASigner(rsa));
        assertThatThrownBy(() -> apple.subject(http, wrong.serialize(), "nonce")).isInstanceOf(IllegalArgumentException.class);
        var forged = new SignedJWT(header, claims.audience("service").build());
        forged.sign(new RSASSASigner(new RSAKeyGenerator(2048).generate()));
        assertThatThrownBy(() -> apple.subject(http, forged.serialize(), "nonce")).isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }

    @Test
    void naverExchangesStateAndRevokesRefreshToken() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://nid.naver.com/oauth2.0/token"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("state=fixture")))
                .andRespond(withSuccess("{\"access_token\":\"access\",\"refresh_token\":\"refresh\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://openapi.naver.com/v1/nid/me"))
                .andExpect(header("Authorization", "Bearer access"))
                .andRespond(withSuccess("{\"resultcode\":\"00\",\"response\":{\"id\":\"member\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://nid.naver.com/oauth2.0/revoke"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("token_type_hint=refresh_token")))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        var client = new SocialOAuthClient(SocialOAuthClient.Provider.NAVER, builder.build(), "id", "secret", "uri", null);
        assertThat(client.authenticate("code", "verifier", "fixture", "nonce", null).identity())
                .isEqualTo(new ExternalIdentity("NAVER", "https://nid.naver.com", "member"));
        client.revoke("refresh");
        server.verify();
    }

    @Test
    void logoutKeepsOtherSessionsAndDeletionRevokesGrantBeforeRejoining() throws Exception {
        var source = new DriverManagerDataSource(SharedPostgresFixture.isolatedDatabaseUrl(), "onmaru_test", "onmaru_test");
        var store = new JdbcIdentityStore(source);
        var vault = new GrantVault(store, Base64.getEncoder().encodeToString(new byte[32]));
        var hasher = new TokenHasher("test-pepper");
        var lifecycle = new MemberLifecycleService(store, hasher, Clock.systemUTC());
        var service = new OAuthLoginService(store, hasher, Clock.systemUTC());
        var provider = SocialOAuthClient.Provider.NAVER.identity;
        java.util.function.Supplier<OAuthLoginResult> login = () -> {
            var start = service.startLogin(new StartOAuthLoginCommand(provider, "nonce", "verifier", null, "/"));
            return service.completeLogin(provider, start.state(), "nonce", "verifier",
                    () -> new OAuthLoginService.VerifiedLogin(new ExternalIdentity("NAVER", provider.issuer(), "id"),
                            member -> vault.save(member, "NAVER", "refresh-value")));
        };
        var first = login.get();
        var second = login.get();
        assertThat(second.memberId()).isEqualTo(first.memberId());
        lifecycle.logout(first.sessionToken());
        assertThat(lifecycle.currentMember(first.sessionToken())).isEmpty();
        assertThat(lifecycle.currentMember(second.sessionToken())).isPresent();
        assertThat(store.claimRevocation("NAVER")).isEmpty();
        var third = login.get();
        vault.save(second.memberId(), "NAVER", "another-refresh");
        lifecycle.requestDeletion(second.sessionToken());
        assertThat(lifecycle.currentMember(third.sessionToken())).isEmpty();
        assertThatThrownBy(login::get).isInstanceOf(IllegalStateException.class);
        vault.drain("NAVER", value -> { throw new IllegalStateException("offline"); });
        var revokedTokens = new java.util.HashSet<String>();
        vault.drain("NAVER", revokedTokens::add);
        assertThat(store.claimRevocation("NAVER")).isEmpty();
        try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            assertThat(statement.executeUpdate("UPDATE onmaru.identity_oauth_grants SET retry_at=now()")).isOne();
        }
        vault.drain("NAVER", revokedTokens::add);
        assertThat(revokedTokens).containsExactlyInAnyOrder("refresh-value", "another-refresh");
        assertThat(login.get().memberId()).isNotEqualTo(first.memberId());
    }
}
