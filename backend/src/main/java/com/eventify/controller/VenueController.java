package com.eventify.controller;

import com.eventify.dto.request.ActiveUpdateRequest;
import com.eventify.dto.request.VenueRequest;
import com.eventify.dto.response.AvailabilitySlotDto;
import com.eventify.dto.response.VenueDto;
import com.eventify.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Venue endpoints (PRD §8.3 — Venues).
 */
@RestController
@RequestMapping("/api/venues")
@RequiredArgsConstructor
public class VenueController {

    private final VenueService venueService;

    @GetMapping({"", "/"})
    public List<VenueDto> list() {
        return venueService.list();
    }

    @GetMapping("/{id}")
    public VenueDto get(@PathVariable Long id) {
        return venueService.get(id);
    }

    @PostMapping({"", "/"})
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public VenueDto create(@Valid @RequestBody VenueRequest request) {
        return venueService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public VenueDto update(@PathVariable Long id, @Valid @RequestBody VenueRequest request) {
        return venueService.update(id, request);
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public VenueDto updateActive(@PathVariable Long id,
                                 @Valid @RequestBody ActiveUpdateRequest request) {
        return venueService.updateActive(id, request.active());
    }

    @GetMapping("/{id}/availability")
    public List<AvailabilitySlotDto> availability(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return venueService.availability(id, date);
    }
}
