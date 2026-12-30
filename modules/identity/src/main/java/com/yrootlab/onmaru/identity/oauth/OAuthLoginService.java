package com.yrootlab.onmaru.identity.oauth;

import com.yrootlab.onmaru.identity.lifecycle.MemberAccessDeniedException;
import com.yrootlab.onmaru.identity.lifecycle.MemberAccessPolicy;
import com.yrootlab.onmaru.identity.profile.MemberProfileGenerator;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;
import java.time.Duration;
import java.util.Base64;

public final class OAuthLoginService {

    private static final Duration STATE_TTL = Duration.ofMinutes(10);
    private static final Duration SESSION_TTL = Duration.ofDays(7);

    private final IdentityStore store;
    private final TokenHasher tokenHasher;
    private final Clock clock;
    private final MemberAccessPolicy accessPolicy;
    private final MemberProfileGenerator profileGenerator;
    private final SecureRandom secureRandom = new SecureRandom();

    public OAuthLoginService(IdentityStore store, TokenHasher tokenHasher, Clock clock) {
        this(store, tokenHasher, clock, MemberAccessPolicy.allowAll(), new MemberProfileGenerator());
    }

    public OAuthLoginService(
            IdentityStore store, TokenHasher tokenHasher, Clock clock, MemberProfileGenerator profileGenerator) {
        this(store, tokenHasher, clock, MemberAccessPolicy.allowAll(), profileGenerator);
    }

    public OAuthLoginService(
            IdentityStore store, TokenHasher tokenHasher, Clock clock, MemberAccessPolicy accessPolicy) {
        this(store, tokenHasher, clock, accessPolicy, new MemberProfileGenerator());
    }

    public OAuthLoginService(
            IdentityStore store,
            TokenHasher tokenHasher,
            Clock clock,
            MemberAccessPolicy accessPolicy,
            MemberProfileGenerator profileGenerator) {
        this.store = store;
        this.tokenHasher = tokenHasher;
        this.clock = clock;
        this.accessPolicy = accessPolicy;
        this.profileGenerator = profileGenerator;
    }

    public OAuthLoginStart startLogin(StartOAuthLoginCommand command) {
        var now = clock.instant();
        var rawState = randomToken();
        var returnPath = normalizeReturnPath(command.returnPath());
        store.saveOAuthState(new OAuthStateRecord(
                tokenHasher.hash(rawState),
                null,
                tokenHasher.hash(command.browserNonce()),
                tokenHasher.hash(command.pkceVerifier()),
                command.explorationId(),
                command.provider().name(),
                returnPath,
                now.plus(STATE_TTL),
                null));
        return new OAuthLoginStart(rawState, returnPath);
    }

    public OAuthLoginResult completeLogin(CompleteOAuthLoginCommand command) {
        return completeLogin(command.expectedProvider(), command.state(), command.browserNonce(), command.pkceVerifier(),
                () -> new VerifiedLogin(command.externalIdentity(), ignored -> {}));
    }

    public record VerifiedLogin(ExternalIdentity identity, java.util.function.Consumer<UUID> beforeSession) {}

    public OAuthLoginResult completeLogin(OAuthProvider provider, String rawState, String nonce, String verifier,
                                          java.util.function.Supplier<VerifiedLogin> exchange) {
        var now = clock.instant();
        var state = store.consumeOAuthState(
                        tokenHasher.hash(rawState),
                        provider.name(),
                        tokenHasher.hash(nonce),
                        tokenHasher.hash(verifier),
                        now)
                .orElseThrow(() -> new OAuthStateRejectedException("invalid oauth state"));
        var login = exchange.get();
        if (!provider.matches(login.identity())) {
            throw new OAuthStateRejectedException("issuer does not match expected provider");
        }
        store.findLinkedMemberId(login.identity()).ifPresent(linkedMemberId -> {
            if (!accessPolicy.allows(linkedMemberId, now)) {
                throw new MemberAccessDeniedException();
            }
        });
        var memberId = store.linkExternalIdentity(login.identity(), profileGenerator::generate, now);
        if (!accessPolicy.allows(memberId, now)) {
            throw new MemberAccessDeniedException();
        }
        login.beforeSession().accept(memberId);
        var sessionToken = randomToken();
        var expiresAt = now.plus(SESSION_TTL);
        store.saveSession(new SessionRecord(tokenHasher.hash(sessionToken), memberId, now, now, expiresAt));
        return new OAuthLoginResult(memberId, sessionToken, state.returnPath(), expiresAt);
    }

    private String randomToken() {
        var bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String normalizeReturnPath(String returnPath) {
        if (returnPath == null || returnPath.isBlank() || !returnPath.startsWith("/") || returnPath.startsWith("//")) {
            return "/discover";
        }
        if (returnPath.contains("\\") || returnPath.contains("\n") || returnPath.contains("\r")) {
            return "/discover";
        }
        return returnPath;
    }
}
