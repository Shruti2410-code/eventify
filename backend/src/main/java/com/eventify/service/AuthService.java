package com.eventify.service;

import com.eventify.dto.request.LoginRequest;
import com.eventify.dto.request.RegisterRequest;
import com.eventify.dto.response.AuthResponse;
import com.eventify.dto.response.UserDto;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.EmailTakenException;
import com.eventify.exception.InvalidCredentialsException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.RollNumberTakenException;
import com.eventify.repository.UserRepository;
import com.eventify.security.EventifyUserDetails;
import com.eventify.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Authentication and registration logic (PRD §6.7, §9.1).
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /**
     * Public student self-registration. Always creates a {@link Role#STUDENT}.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String rollNumber = request.rollNumber().trim();

        if (userRepository.existsByEmail(email)) {
            throw new EmailTakenException(email);
        }
        if (userRepository.existsByRollNumber(rollNumber)) {
            throw new RollNumberTakenException(rollNumber);
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.STUDENT);
        user.setRollNumber(rollNumber);
        user.setDepartment(request.department().trim());
        user.setYearOfStudy(request.yearOfStudy().byteValue());
        user.setActive(true);

        User saved = userRepository.save(user);
        return buildAuthResponse(saved);
    }

    /**
     * Authenticates a user. Unknown email, wrong password and inactive users
     * all return the same {@link InvalidCredentialsException} (PRD §9.1).
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(InvalidCredentialsException::new);

        if (!user.isActive()) {
            throw new InvalidCredentialsException();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        return buildAuthResponse(user);
    }

    /**
     * Returns the currently authenticated user.
     */
    @Transactional(readOnly = true)
    public UserDto me() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof EventifyUserDetails details)) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required");
        }

        User user = userRepository.findById(details.getUserId())
                .orElseThrow(() -> new NotFoundException("User not found: " + details.getUserId()));
        return userMapper.toDto(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        long expiresInSeconds = jwtService.getExpiryMillis() / 1000;
        return AuthResponse.of(token, expiresInSeconds, userMapper.toDto(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
