package com.aegis.trivia.gameplay.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Mints and verifies server-only HMAC-SHA256 {@code roundToken} capability tokens (ADR-004).
 * Uses constant-time {@link MessageDigest#isEqual} verification; the secret never leaves the backend.
 */
@Component
class RoundTokenService {

    private static final String HMAC_ALGO = "HmacSHA256";
    private final byte[] signingKey;

    RoundTokenService() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        this.signingKey = key;
    }

    String sign(String userId, UUID attemptId, UUID questionId, long expiresAtEpochMs) {
        String payload = canonicalPayload(userId, attemptId, questionId, expiresAtEpochMs);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(computeMac(payload));
    }

    boolean verify(String token, String userId, UUID attemptId, UUID questionId, long expiresAtEpochMs) {
        String expected = sign(userId, attemptId, questionId, expiresAtEpochMs);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] computeMac(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(signingKey, HMAC_ALGO));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 signing failed", ex);
        }
    }

    private static String canonicalPayload(String userId, UUID attemptId, UUID questionId, long expiresAtEpochMs) {
        return userId + "|" + attemptId + "|" + questionId + "|" + expiresAtEpochMs;
    }
}
