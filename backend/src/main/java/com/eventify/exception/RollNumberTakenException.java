package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — roll number already registered. */
public class RollNumberTakenException extends EventifyException {
    public RollNumberTakenException(String rollNumber) {
        super(ErrorCode.ROLL_NUMBER_TAKEN, HttpStatus.CONFLICT, "Roll number already registered: " + rollNumber);
    }
}
