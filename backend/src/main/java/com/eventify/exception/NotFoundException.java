package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 404 — entity not found. */
public class NotFoundException extends EventifyException {
    public NotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, message);
    }
}
