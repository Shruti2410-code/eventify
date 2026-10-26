package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 400 — registration deadline passed or event is not in PUBLISHED state. */
public class RegistrationClosedException extends EventifyException {
    public RegistrationClosedException(String message) {
        super(ErrorCode.REGISTRATION_CLOSED, HttpStatus.BAD_REQUEST, message);
    }
}
