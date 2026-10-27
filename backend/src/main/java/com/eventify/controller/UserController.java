package com.eventify.controller;

import com.eventify.dto.request.ActiveUpdateRequest;
import com.eventify.dto.request.RoleUpdateRequest;
import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.UserDto;
import com.eventify.entity.Role;
import com.eventify.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * User administration endpoints (PRD §8.3 — Users). SUPER_ADMIN only.
 */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping({"", "/"})
    public PageResponse<UserDto> list(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 10, sort = "name", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return userService.list(role, q, pageable);
    }

    @PatchMapping("/{id}/role")
    public UserDto updateRole(@PathVariable Long id,
                              @Valid @RequestBody RoleUpdateRequest request) {
        return userService.updateRole(id, request.role());
    }

    @PatchMapping("/{id}/active")
    public UserDto updateActive(@PathVariable Long id,
                                @Valid @RequestBody ActiveUpdateRequest request) {
        return userService.updateActive(id, request.active());
    }
}
