package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.exception.QrExpiredException;
import com.eventify.exception.QrInvalidException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * HMAC-SHA256 attendance QR tokens (PRD §7.2).
 *
 * <p>Token format:
 * {@code v1:<eventId>:<rotationWindow>:<base64url(HMAC-SHA256(payload))>}
 * where {@code payload} is {@code v1:<eventId>:<rotationWindow>}.
 *
 * <p>The rotation window is {@code floor(epochSeconds / qr-rotation-seconds)}.
 * Validation accepts the current window and the immediately preceding window,
 * so a displayed QR remains usable across one boundary while old screenshots
 * stop working quickly. Tokens from older windows are reported as expired;
 * future-dated windows are rejected as invalid.
 */
@Service
public class AttendanceTokenServiceImpl implements AttendanceTokenService {

    private static final String VERSION = "v1";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;

    private final byte[] signingSecret;
    private final int rotationSeconds;

    public AttendanceTokenServiceImpl(
            @Value("${QR_HMAC_SECRET:}") String qrHmacSecret,
            EventifyProperties properties) {
        this.signingSecret = validateSecret(qrHmacSecret);
        this.rotationSeconds = Math.max(1, properties.getAttendance().getQrRotationSeconds());
    }

    @Override
    public String generate(Long eventId, Instant now) {
        if (eventId == null || eventId <= 0 || now == null) {
            throw new IllegalArgumentException(
                    "A positive event id and a non-null instant are required to generate a QR token");
        }

        long window = windowFor(now);
        String payload = payload(eventId, window);
        return payload + ":" + encodeSignature(sign(payload));
    }

    @Override
    public Long validate(String token, Instant now) {
        if (token == null || now == null) {
            throw new QrInvalidException();
        }

        String[] parts = token.trim().split(":", -1);
        if (parts.length != 4 || !VERSION.equals(parts[0])) {
            throw new QrInvalidException();
        }

        long eventId;
        long tokenWindow;
        try {
            eventId = Long.parseLong(parts[1]);
            tokenWindow = Long.parseLong(parts[2]);
        } catch (NumberFormatException ex) {
            throw new QrInvalidException();
        }

        if (eventId <= 0 || tokenWindow < 0) {
            throw new QrInvalidException();
        }

        // Rebuild the canonical payload from parsed values rather than reusing the
        // raw token text, so alternate representations (e.g. leading zeroes) fail.
        String payload = payload(eventId, tokenWindow);
        if (!signatureMatches(payload, parts[3])) {
            throw new QrInvalidException();
        }

        long currentWindow = windowFor(now);
        if (tokenWindow < currentWindow - 1) {
            throw new QrExpiredException();
        }
        if (tokenWindow > currentWindow) {
            // Validly signed but not yet current: only possible with clock skew or
            // a token minted for a future window. Do not extend its lifetime.
            throw new QrInvalidException();
        }

        return eventId;
    }

    private long windowFor(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), rotationSeconds);
    }

    private static String payload(long eventId, long window) {
        return VERSION + ":" + eventId + ":" + window;
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingSecret, HMAC_ALGORITHM));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            // Do not include the secret or payload in the message.
            throw new IllegalStateException("Unable to compute attendance token signature", ex);
        }
    }

    private static String encodeSignature(byte[] signature) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
    }

    private boolean signatureMatches(String payload, String encodedSignature) {
        byte[] provided;
        try {
            provided = Base64.getUrlDecoder().decode(encodedSignature);
        } catch (IllegalArgumentException ex) {
            return false;
        }

        byte[] expected = sign(payload);
        return MessageDigest.isEqual(expected, provided);
    }

    private static byte[] validateSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("QR_HMAC_SECRET is missing");
        }

        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "QR_HMAC_SECRET must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        return bytes;
    }
}
