package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 403 — student is not registered for the event. */
public class NotRegisteredException extends EventifyException {
    public NotRegisteredException() {
        super(ErrorCode.NOT_REGISTERED, HttpStatus.FORBIDDEN,
              "You are not registered for this event.");
    }
}
