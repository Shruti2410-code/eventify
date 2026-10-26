package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — venue already has an active booking overlapping the requested time. */
public class VenueConflictException extends EventifyException {
    public VenueConflictException(String message) {
        super(ErrorCode.VENUE_CONFLICT, HttpStatus.CONFLICT, message);
    }
}
