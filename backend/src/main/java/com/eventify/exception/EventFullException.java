package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — event is at full capacity. */
public class EventFullException extends EventifyException {
    public EventFullException() {
        super(ErrorCode.EVENT_FULL, HttpStatus.CONFLICT, "Event has reached its maximum capacity.");
    }
}
