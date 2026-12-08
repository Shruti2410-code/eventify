package com.eventify.service;

import com.eventify.entity.Certificate;
import com.eventify.entity.Event;
import com.eventify.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * HMAC-SHA256 certificate signatures (PRD §7.3).
 *
 * <p>Canonical signed payload:
 * <pre>
 * eventify-certificate-v1
 * code=&lt;certificateCode&gt;
 * eventId=&lt;eventId&gt;
 * userId=&lt;userId&gt;
 * issuedAtEpochMillis=&lt;issuedAt.toEpochMilli()&gt;
 * </pre>
 *
 * <p>The payload binds the unguessable certificate code to the student and
 * event identities and the original issue time. Names, titles and status are
 * deliberately excluded because they are mutable display/state values; the
 * public verification flow checks status separately from the signature.
 *
 * <p>Signatures are URL-safe Base64 without padding so they can be embedded in
 * the verification URL and QR code without escaping. Verification uses
 * constant-time comparison.
 */
@Service
public class CertificateSignatureServiceImpl implements CertificateSignatureService {

    private static final String VERSION = "eventify-certificate-v1";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;

    private final byte[] signingSecret;

    public CertificateSignatureServiceImpl(
            @Value("${CERT_HMAC_SECRET:}") String certHmacSecret) {
        this.signingSecret = validateSecret(certHmacSecret);
    }

    @Override
    public String newCode() {
        return UUID.randomUUID().toString();
    }

    @Override
    public String sign(Certificate certificate) {
        return encodeSignature(hmac(canonicalPayload(certificate)));
    }

    @Override
    public boolean verify(Certificate certificate, String signature) {
        if (certificate == null || signature == null || signature.isBlank()) {
            return false;
        }

        byte[] provided;
        try {
            provided = Base64.getUrlDecoder().decode(signature);
        } catch (IllegalArgumentException ex) {
            return false;
        }

        byte[] expected;
        try {
            expected = hmac(canonicalPayload(certificate));
        } catch (IllegalArgumentException ex) {
            // Fail closed if the stored certificate lacks identity/issuance data.
            return false;
        }

        return MessageDigest.isEqual(expected, provided);
    }

    /**
     * Builds the exact canonical payload used by both signing and verification.
     * Field names make the representation self-describing and prevent field
     * values from being silently reordered.
     */
    private static String canonicalPayload(Certificate certificate) {
        if (certificate == null) {
            throw new IllegalArgumentException(
                    "A certificate is required to build the signing payload");
        }

        String code = certificate.getCertificateCode();
        Event event = certificate.getEvent();
        User user = certificate.getUser();
        Instant issuedAt = certificate.getIssuedAt();

        if (code == null || code.isBlank()
                || event == null || event.getId() == null
                || user == null || user.getId() == null
                || issuedAt == null) {
            throw new IllegalArgumentException(
                    "Certificate code, event, student and issue time are required for signing");
        }

        return VERSION
                + "\ncode=" + code
                + "\neventId=" + event.getId()
                + "\nuserId=" + user.getId()
                + "\nissuedAtEpochMillis=" + issuedAt.toEpochMilli();
    }

    private byte[] hmac(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingSecret, HMAC_ALGORITHM));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            // Never include the secret or payload in the exception message.
            throw new IllegalStateException(
                    "Unable to compute certificate signature", ex);
        }
    }

    private static String encodeSignature(byte[] signature) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
    }

    private static byte[] validateSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("CERT_HMAC_SECRET is missing");
        }

        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "CERT_HMAC_SECRET must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        return bytes;
    }
}
