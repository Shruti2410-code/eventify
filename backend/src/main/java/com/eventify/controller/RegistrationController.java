package com.eventify.controller;

import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.RegistrationDto;
import com.eventify.entity.RegistrationStatus;
import com.eventify.service.RegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration endpoints (PRD §8.3 — Registrations, rules §6.4).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;

    @PostMapping("/events/{id}/register")
    @PreAuthorize("hasRole('STUDENT')")
    public RegistrationDto register(@PathVariable Long id) {
        return registrationService.register(id);
    }

    @DeleteMapping("/events/{id}/register")
    @PreAuthorize("hasRole('STUDENT')")
    public RegistrationDto cancel(@PathVariable Long id) {
        return registrationService.cancel(id);
    }

    @GetMapping("/me/registrations")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<RegistrationDto> myRegistrations(
            @RequestParam(required = false) RegistrationStatus status,
            @PageableDefault(size = 10, sort = "registeredAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return registrationService.myRegistrations(status, pageable);
    }

    @GetMapping("/events/{id}/registrations")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public PageResponse<RegistrationDto> eventRegistrations(
            @PathVariable Long id,
            @PageableDefault(size = 10, sort = "registeredAt", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return registrationService.listEventRegistrations(id, pageable);
    }
}
