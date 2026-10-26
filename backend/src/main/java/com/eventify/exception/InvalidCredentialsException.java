package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 401 — invalid credentials (wrong email or password). */
public class InvalidCredentialsException extends EventifyException {
    public InvalidCredentialsException() {
        super(ErrorCode.INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }
}
