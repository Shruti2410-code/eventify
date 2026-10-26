package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — student has already registered for this event. */
public class AlreadyRegisteredException extends EventifyException {
    public AlreadyRegisteredException() {
        super(ErrorCode.ALREADY_REGISTERED, HttpStatus.CONFLICT, "You are already registered for this event.");
    }
}
