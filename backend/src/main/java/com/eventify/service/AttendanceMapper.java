package com.eventify.service;

import com.eventify.dto.response.AttendanceDto;
import com.eventify.entity.Attendance;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Attendance} entities to {@link AttendanceDto} responses (PRD §8.4).
 */
@Component
public class AttendanceMapper {

    public AttendanceDto toDto(Attendance attendance) {
        AttendanceDto.UserSummary user = new AttendanceDto.UserSummary(
                attendance.getUser().getId(),
                attendance.getUser().getName(),
                attendance.getUser().getRollNumber(),
                attendance.getUser().getDepartment(),
                attendance.getUser().getYearOfStudy() == null
                        ? null
                        : attendance.getUser().getYearOfStudy().intValue()
        );

        return new AttendanceDto(
                attendance.getId(),
                attendance.getEvent().getId(),
                user,
                attendance.getMarkedAt(),
                attendance.getMethod()
        );
    }
}
