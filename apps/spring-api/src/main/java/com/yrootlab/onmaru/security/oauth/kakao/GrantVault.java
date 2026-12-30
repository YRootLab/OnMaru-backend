package com.yrootlab.onmaru.security.oauth.kakao;

import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Consumer;

final class GrantVault {
    private final JdbcIdentityStore store;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    GrantVault(JdbcIdentityStore store, String encodedKey) {
        this.store = store;
        var bytes = Base64.getDecoder().decode(encodedKey);
        if (bytes.length != 32) throw new IllegalArgumentException("Expected 32-byte OAuth grant key");
        key = new SecretKeySpec(bytes, "AES");
    }

    void save(UUID member, String provider, String token) {
        if (token == null || token.isBlank()) {
            store.saveGrant(member, provider, null, null);
            return;
        }
        var iv = new byte[12];
        random.nextBytes(iv);
        var encrypted = crypt(Cipher.ENCRYPT_MODE, member, provider, iv, token.getBytes(StandardCharsets.UTF_8));
        try {
            var fingerprint = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            store.saveGrant(member, provider, ByteBuffer.allocate(12 + encrypted.length).put(iv).put(encrypted).array(), fingerprint);
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    void drain(String provider, Consumer<String> revoke) {
        var pending = store.claimRevocation(provider);
        if (pending.isEmpty()) return;
        var grant = pending.get();
        try {
            var buffer = ByteBuffer.wrap(grant.ciphertext());
            var iv = new byte[12];
            buffer.get(iv);
            var encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            var token = crypt(Cipher.DECRYPT_MODE, grant.member(), provider, iv, encrypted);
            revoke.accept(new String(token, StandardCharsets.UTF_8));
            store.finishRevocation(grant);
        } catch (RuntimeException failed) {
            LoggerFactory.getLogger(GrantVault.class).warn("OAuth revocation pending for {}", provider);
        }
    }

    private byte[] crypt(int mode, UUID member, String provider, byte[] iv, byte[] input) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD((member + ":" + provider).getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("OAuth grant unavailable");
        }
    }
}
