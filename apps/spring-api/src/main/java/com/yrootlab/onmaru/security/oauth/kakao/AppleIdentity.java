package com.yrootlab.onmaru.security.oauth.kakao;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.web.client.RestClient;

import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

final class AppleIdentity {
    static final String ISSUER = "https://appleid.apple.com";
    private final String audience;
    private final String team;
    private final String keyId;
    private final ECPrivateKey signingKey;
    private final Clock clock;
    private JWKSet keys;
    private Instant refreshAt = Instant.MIN;

    AppleIdentity(String audience, String team, String keyId, String key, Clock clock) {
        this.audience = audience;
        this.team = team;
        this.keyId = keyId;
        this.clock = clock;
        try {
            signingKey = (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(key)));
        } catch (Exception invalid) {
            throw new IllegalArgumentException("Invalid Apple signing key");
        }
    }

    String clientSecret() {
        var now = clock.instant();
        var claims = new JWTClaimsSet.Builder().issuer(team).subject(audience).audience(ISSUER)
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(keyId).build(), claims);
        try {
            jwt.sign(new ECDSASigner(signingKey));
            return jwt.serialize();
        } catch (Exception failed) {
            throw new IllegalStateException("Apple client authentication failed");
        }
    }

    synchronized String subject(RestClient http, String token, String nonce) {
        try {
            var jwt = SignedJWT.parse(token);
            var kid = jwt.getHeader().getKeyID();
            if (kid == null || !JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
                throw new IllegalArgumentException();
            }
            var now = clock.instant();
            if (keys == null || !now.isBefore(refreshAt) || keys.getKeyByKeyId(kid) == null) {
                keys = JWKSet.parse(http.get().uri(ISSUER + "/auth/keys").retrieve().body(String.class));
                refreshAt = now.plusSeconds(3600);
            }
            if (!(keys.getKeyByKeyId(kid) instanceof RSAKey key) || !jwt.verify(new RSASSAVerifier(key))) {
                throw new IllegalArgumentException();
            }
            var claims = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer()) || !java.util.List.of(audience).equals(claims.getAudience())
                    || !claims.getExpirationTime().toInstant().isAfter(now)
                    || claims.getIssueTime().toInstant().isAfter(now.plusSeconds(60))
                    || !nonce.equals(claims.getStringClaim("nonce"))) {
                throw new IllegalArgumentException();
            }
            return claims.getSubject();
        } catch (Exception invalid) {
            throw new IllegalArgumentException("Apple ID token rejected");
        }
    }
}
