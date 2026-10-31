package com.eventify.controller;

import com.eventify.dto.request.CancelEventRequest;
import com.eventify.dto.request.EventRequest;
import com.eventify.dto.response.EventDto;
import com.eventify.dto.response.PageResponse;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Event endpoints (PRD §8.3 — Events, lifecycle §6.1).
 */
@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    @GetMapping({"", "/"})
    public PageResponse<EventDto> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long clubId,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) Long venueId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "false") boolean upcoming,
            @PageableDefault(size = 10, sort = "startTime", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return eventService.listPublic(
                q, clubId, category, venueId, from, to, upcoming, pageable);
    }

    @GetMapping("/manage")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public PageResponse<EventDto> listManage(
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) Long clubId,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return eventService.listManage(status, clubId, pageable);
    }

    @GetMapping("/{id}")
    public EventDto get(@PathVariable Long id) {
        return eventService.get(id);
    }

    @PostMapping({"", "/"})
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public EventDto create(@Valid @RequestBody EventRequest request) {
        return eventService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public EventDto update(@PathVariable Long id,
                           @Valid @RequestBody EventRequest request) {
        return eventService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        eventService.delete(id);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public EventDto publish(@PathVariable Long id) {
        return eventService.publish(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public EventDto cancel(@PathVariable Long id,
                           @Valid @RequestBody(required = false) CancelEventRequest request) {
        return eventService.cancel(id, request == null ? null : request.reason());
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public EventDto complete(@PathVariable Long id) {
        return eventService.complete(id);
    }
}
