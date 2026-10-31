package com.eventify.dto.response;

import java.util.List;

/**
 * Attendance list response with the summary header required by PRD §8.3.
 * The paged fields follow the standard shape from PRD §8.1.
 */
public record EventAttendanceResponse(
        long registeredCount,
        long attendedCount,
        List<AttendanceDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static EventAttendanceResponse from(long registeredCount,
                                               long attendedCount,
                                               PageResponse<AttendanceDto> page) {
        return new EventAttendanceResponse(
                registeredCount,
                attendedCount,
                page.content(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages()
        );
    }
}
