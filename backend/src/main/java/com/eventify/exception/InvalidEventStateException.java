package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — action not allowed in the event's current status. */
public class InvalidEventStateException extends EventifyException {
    public InvalidEventStateException(String message) {
        super(ErrorCode.INVALID_EVENT_STATE, HttpStatus.CONFLICT, message);
    }
}
