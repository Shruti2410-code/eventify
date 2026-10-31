package com.eventify.dto.response;

import java.time.Instant;

/**
 * Current attendance QR for an event (PRD §8.4).
 *
 * <p>{@code qrImageBase64} is the Base64 encoding of a PNG image, without a
 * data-URI prefix.
 */
public record AttendanceQrResponse(
        Long eventId,
        String token,
        String qrImageBase64,
        Instant expiresAt,
        int refreshInSeconds
) {
}
