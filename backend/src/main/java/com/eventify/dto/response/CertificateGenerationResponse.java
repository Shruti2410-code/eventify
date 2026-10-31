package com.eventify.dto.response;

/**
 * Result of idempotent bulk certificate generation (PRD §8.3).
 */
public record CertificateGenerationResponse(
        int created,
        int alreadyExisted
) {
}
