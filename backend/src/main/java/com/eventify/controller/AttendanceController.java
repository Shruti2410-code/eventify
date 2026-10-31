package com.eventify.controller;

import com.eventify.dto.request.MarkAttendanceRequest;
import com.eventify.dto.request.ManualAttendanceRequest;
import com.eventify.dto.response.AttendanceDto;
import com.eventify.dto.response.AttendanceQrResponse;
import com.eventify.dto.response.EventAttendanceResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.service.AttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Attendance endpoints (PRD §8.3 — Attendance, rules §6.5).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @GetMapping("/events/{id}/attendance/qr")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public AttendanceQrResponse currentQr(@PathVariable Long id) {
        return attendanceService.getCurrentQr(id);
    }

    @PostMapping("/attendance/mark")
    @PreAuthorize("hasRole('STUDENT')")
    public AttendanceDto mark(@Valid @RequestBody MarkAttendanceRequest request) {
        return attendanceService.mark(request.token());
    }

    @PostMapping("/events/{id}/attendance/manual")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public AttendanceDto markManual(@PathVariable Long id,
                                    @Valid @RequestBody ManualAttendanceRequest request) {
        return attendanceService.markManual(id, request.userId());
    }

    @GetMapping("/events/{id}/attendance")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public EventAttendanceResponse list(
            @PathVariable Long id,
            @PageableDefault(size = 10, sort = "markedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return attendanceService.listEventAttendance(id, pageable);
    }

    @GetMapping("/events/{id}/attendance/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public ResponseEntity<byte[]> export(@PathVariable Long id) {
        byte[] csv = attendanceService.exportCsv(id);

        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"attendance-event-" + id + ".csv\"")
                .body(csv);
    }

    @GetMapping("/me/attendance")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<AttendanceDto> myAttendance(
            @PageableDefault(size = 10, sort = "markedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return attendanceService.myAttendance(pageable);
    }
}
