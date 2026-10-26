package com.eventify.exception;

/**
 * Canonical error codes returned in every error response (PRD §8.2).
 * These are included in the {@code code} field of the error JSON.
 */
public enum ErrorCode {

    // 400 Validation / bad request
    VALIDATION_FAILED,
    BAD_REQUEST_RULE,

    // 401 Unauthorised
    UNAUTHORIZED,
    INVALID_CREDENTIALS,

    // 403 Forbidden
    FORBIDDEN,

    // 404 Not found
    NOT_FOUND,

    // 409 Conflict — user
    EMAIL_TAKEN,
    ROLL_NUMBER_TAKEN,

    // 409 Conflict — venue / club / event
    VENUE_CONFLICT,
    CLUB_EVENT_CONFLICT,
    STUDENT_SCHEDULE_CONFLICT,
    EVENT_FULL,
    ALREADY_REGISTERED,

    // 400 Business rules on events / registration / attendance
    REGISTRATION_CLOSED,
    INVALID_EVENT_STATE,

    // 403 Attendance / certificate
    NOT_REGISTERED,

    // 400 Attendance window / QR
    ATTENDANCE_WINDOW_CLOSED,
    QR_INVALID,
    QR_EXPIRED,

    // 403 Certificate
    CERTIFICATE_NOT_ELIGIBLE,
}
