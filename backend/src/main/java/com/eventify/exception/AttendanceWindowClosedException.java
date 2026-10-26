package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 400 — request is outside the attendance marking window. */
public class AttendanceWindowClosedException extends EventifyException {
    public AttendanceWindowClosedException() {
        super(ErrorCode.ATTENDANCE_WINDOW_CLOSED, HttpStatus.BAD_REQUEST,
              "Attendance marking window is not open for this event.");
    }
}
