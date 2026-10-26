package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — club already has a published event overlapping the requested time. */
public class ClubConflictException extends EventifyException {
    public ClubConflictException(String message) {
        super(ErrorCode.CLUB_EVENT_CONFLICT, HttpStatus.CONFLICT, message);
    }
}
