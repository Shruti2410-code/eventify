package com.eventify.service;

import com.eventify.entity.User;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.UserRepository;
import com.eventify.security.EventifyUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Resolves the authenticated user from the security context. Services use this
 * instead of trusting controller-provided ids (PRD §4, §9.1).
 */
@Service
@RequiredArgsConstructor
public class CurrentUserService {

    private final UserRepository userRepository;

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof EventifyUserDetails details)) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required");
        }

        return userRepository.findById(details.getUserId())
                .orElseThrow(() -> new NotFoundException(
                        "User not found: " + details.getUserId()));
    }
}
