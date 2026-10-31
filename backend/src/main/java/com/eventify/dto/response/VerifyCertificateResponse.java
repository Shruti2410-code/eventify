package com.eventify.dto.response;

import com.eventify.entity.CertificateStatus;

import java.time.Instant;

/**
 * Public certificate verification response (PRD §8.4).
 *
 * <p>For an invalid signature or unknown code the response is HTTP 200 with
 * {@code valid=false} and every other field null. Email and roll number are
 * never included.
 */
public record VerifyCertificateResponse(
        boolean valid,
        CertificateStatus status,
        String holderName,
        String eventTitle,
        String clubName,
        Instant eventDate,
        Instant issuedAt
) {
}
