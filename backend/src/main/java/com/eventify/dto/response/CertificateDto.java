package com.eventify.dto.response;

import com.eventify.entity.CertificateStatus;

import java.time.Instant;

/**
 * Certificate representation returned by the API (PRD §8.4).
 */
public record CertificateDto(
        Long id,
        Long eventId,
        String eventTitle,
        String clubName,
        String certificateCode,
        CertificateStatus status,
        Instant issuedAt,
        UserSummary user
) {

    /**
     * Minimal user reference embedded in a certificate response (PRD §8.4).
     */
    public record UserSummary(
            Long id,
            String name,
            String rollNumber
    ) {
    }
}
