package com.eventify.controller;

import com.eventify.dto.request.ActiveUpdateRequest;
import com.eventify.dto.request.ClubMemberRequest;
import com.eventify.dto.request.ClubRequest;
import com.eventify.dto.response.ClubDto;
import com.eventify.dto.response.UserDto;
import com.eventify.service.ClubService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Club endpoints (PRD §8.3 — Clubs).
 */
@RestController
@RequestMapping("/api/clubs")
@RequiredArgsConstructor
public class ClubController {

    private final ClubService clubService;

    @GetMapping({"", "/"})
    public List<ClubDto> list() {
        return clubService.list();
    }

    @GetMapping("/{id}")
    public ClubDto get(@PathVariable Long id) {
        return clubService.get(id);
    }

    @PostMapping({"", "/"})
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ClubDto create(@Valid @RequestBody ClubRequest request) {
        return clubService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ClubDto update(@PathVariable Long id, @Valid @RequestBody ClubRequest request) {
        return clubService.update(id, request);
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ClubDto updateActive(@PathVariable Long id,
                                @Valid @RequestBody ActiveUpdateRequest request) {
        return clubService.updateActive(id, request.active());
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public List<UserDto> listMembers(@PathVariable Long id) {
        return clubService.listMembers(id);
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto addMember(@PathVariable Long id,
                             @Valid @RequestBody ClubMemberRequest request) {
        return clubService.addMember(id, request);
    }

    @DeleteMapping("/{id}/members/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable Long id, @PathVariable Long userId) {
        clubService.removeMember(id, userId);
    }
}
