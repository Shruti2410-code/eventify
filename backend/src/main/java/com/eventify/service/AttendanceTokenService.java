package com.eventify.service;

import java.time.Instant;

/**
 * Attendance QR token contract (PRD §7.2).
 *
 * <p>Tokens are stateless, signed and time-window based. The caller supplies
 * the instant used for generation/validation so the window calculation is
 * deterministic in tests.
 */
public interface AttendanceTokenService {

    /** Returns a signed, short-lived token for the event at the given instant. */
    String generate(Long eventId, Instant now);

    /** Validates signature and freshness. Returns the eventId encoded in the token.
     *  Throws QrInvalidException (QR_INVALID) or QrExpiredException (QR_EXPIRED). */
    Long validate(String token, Instant now);
}
