package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — email already registered. */
public class EmailTakenException extends EventifyException {
    public EmailTakenException(String email) {
        super(ErrorCode.EMAIL_TAKEN, HttpStatus.CONFLICT, "Email already registered: " + email);
    }
}
