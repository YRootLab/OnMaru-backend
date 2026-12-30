package com.yrootlab.onmaru.security.oauth.kakao;

import com.yrootlab.onmaru.identity.oauth.OAuthLoginService.VerifiedLogin;
import com.yrootlab.onmaru.identity.oauth.OAuthLoginService;
import com.yrootlab.onmaru.identity.oauth.OAuthProvider;
import com.yrootlab.onmaru.identity.oauth.StartOAuthLoginCommand;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

record OAuthBrowserFlow(OAuthLoginService oauthLoginService, OAuthNonceGenerator nonceGenerator,
                        OAuthProvider provider, String clientId, String redirectUri, String authorizeUri,
                        String frontendBaseUrl, Exchange exchange) {
    interface Exchange {
        VerifiedLogin authenticate(String code, String verifier, String state, String nonce);
    }

    private static final String NONCE_COOKIE = "__Host-onmaru-oauth-nonce";
    private static final String VERIFIER_COOKIE = "__Host-onmaru-oauth-verifier";
    private static final String SESSION_COOKIE = "__Host-onmaru-session";

    ResponseEntity<Void> start(String returnTo, UUID explorationId) {
        var nonce = nonceGenerator.generate();
        var verifier = nonceGenerator.generate();
        var started = oauthLoginService.startLogin(new StartOAuthLoginCommand(
                provider,
                nonce,
                verifier,
                explorationId,
                returnTo));
        var location = UriComponentsBuilder.fromUriString(authorizeUri)
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("state", started.state());
        if (provider.name().equals("GOOGLE") || provider.name().equals("KAKAO")) {
            location.queryParam("code_challenge", codeChallenge(verifier)).queryParam("code_challenge_method", "S256");
        }
        if (provider.name().equals("GOOGLE")) {
            location.queryParam("scope", "openid").queryParam("access_type", "offline").queryParam("prompt", "consent");
        }
        if (provider.name().equals("APPLE")) {
            location.queryParam("response_mode", "query").queryParam("nonce", nonce);
        }
        var target = location
                .build()
                .toUri();
        return noStoreRedirect(302, target, nonceCookie(nonce), verifierCookie(verifier));
    }

    ResponseEntity<Void> complete(String code, String state, String error, String browserNonce, String codeVerifier) {
        if (error != null
                || code == null
                || code.isBlank()
                || state == null
                || state.isBlank()
                || browserNonce == null
                || codeVerifier == null) {
            return noStoreRedirect(303, frontendRedirect("/discover", "failed"), expireNonceCookie(), expireVerifierCookie());
        }
        try {
            var result = oauthLoginService.completeLogin(provider, state, browserNonce, codeVerifier,
                    () -> exchange.authenticate(code, codeVerifier, state, browserNonce));
            return noStoreRedirect(
                    303,
                    frontendRedirect(result.returnPath(), "success"),
                    sessionCookie(result.sessionToken()),
                    expireNonceCookie(),
                    expireVerifierCookie());
        } catch (RuntimeException exception) {
            return noStoreRedirect(303, frontendRedirect("/discover", "failed"), expireNonceCookie(), expireVerifierCookie());
        }
    }

    private ResponseEntity<Void> noStoreRedirect(int status, URI location, ResponseCookie... cookies) {
        var builder = ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.LOCATION, location.toString());
        for (var cookie : cookies) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.build();
    }

    private ResponseCookie nonceCookie(String nonce) {
        return ResponseCookie.from(NONCE_COOKIE, nonce)
                .path("/")
                .secure(true)
                .httpOnly(true)
                .sameSite("Lax")
                .maxAge(Duration.ofMinutes(10))
                .build();
    }

    private ResponseCookie verifierCookie(String verifier) {
        return ResponseCookie.from(VERIFIER_COOKIE, verifier)
                .path("/")
                .secure(true)
                .httpOnly(true)
                .sameSite("Lax")
                .maxAge(Duration.ofMinutes(10))
                .build();
    }

    private ResponseCookie sessionCookie(String sessionToken) {
        return ResponseCookie.from(SESSION_COOKIE, sessionToken)
                .path("/")
                .secure(true)
                .httpOnly(true)
                .sameSite("None")
                .maxAge(Duration.ofDays(7))
                .build();
    }

    private ResponseCookie expireNonceCookie() {
        return ResponseCookie.from(NONCE_COOKIE, "")
                .path("/")
                .secure(true)
                .httpOnly(true)
                .sameSite("Lax")
                .maxAge(Duration.ZERO)
                .build();
    }

    private ResponseCookie expireVerifierCookie() {
        return ResponseCookie.from(VERIFIER_COOKIE, "")
                .path("/")
                .secure(true)
                .httpOnly(true)
                .sameSite("Lax")
                .maxAge(Duration.ZERO)
                .build();
    }

    private String codeChallenge(String verifier) {
        try {
            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String withAuthStatus(String returnPath, String status) {
        var separator = returnPath.contains("?") ? "&" : "?";
        return returnPath + separator + "auth=" + status;
    }

    private URI frontendRedirect(String returnPath, String status) {
        return URI.create(frontendBaseUrl).resolve(withAuthStatus(returnPath, status));
    }
}
