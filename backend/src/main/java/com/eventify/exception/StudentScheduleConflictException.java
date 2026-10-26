package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 409 — student already has a registered event overlapping this one. */
public class StudentScheduleConflictException extends EventifyException {
    public StudentScheduleConflictException() {
        super(ErrorCode.STUDENT_SCHEDULE_CONFLICT, HttpStatus.CONFLICT,
              "You are already registered for another event that overlaps this time.");
    }
}
