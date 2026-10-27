package com.eventify.service;

import com.eventify.dto.request.LoginRequest;
import com.eventify.dto.request.RegisterRequest;
import com.eventify.dto.response.AuthResponse;
import com.eventify.dto.response.UserDto;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.EmailTakenException;
import com.eventify.exception.InvalidCredentialsException;
import com.eventify.exception.RollNumberTakenException;
import com.eventify.repository.UserRepository;
import com.eventify.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for {@link AuthService} — no Spring context, no database.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final long EXPIRY_MILLIS = 86_400_000L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserMapper userMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    // ------------------------------------------------------------------ //
    //  Register                                                           //
    // ------------------------------------------------------------------ //

    @Test
    void registerCreatesStudentAndReturnsToken() {
        RegisterRequest request = new RegisterRequest(
                " Test Student ",
                " Student@Example.COM ",
                "password1",
                " R001 ",
                " CSE ",
                2);

        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(userRepository.existsByRollNumber("R001")).thenReturn(false);
        when(passwordEncoder.encode("password1")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");
        when(jwtService.getExpiryMillis()).thenReturn(EXPIRY_MILLIS);

        UserDto expectedUser = new UserDto(
                42L, "Test Student", "student@example.com", Role.STUDENT,
                "R001", "CSE", 2, true, List.of());
        when(userMapper.toDto(any(User.class))).thenReturn(expectedUser);

        AuthResponse response = authService.register(request);

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(86_400L);
        assertThat(response.user()).isEqualTo(expectedUser);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();

        assertThat(saved.getName()).isEqualTo("Test Student");
        assertThat(saved.getEmail()).isEqualTo("student@example.com");
        assertThat(saved.getPasswordHash()).isEqualTo("encoded-password");
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getRollNumber()).isEqualTo("R001");
        assertThat(saved.getDepartment()).isEqualTo("CSE");
        assertThat(saved.getYearOfStudy()).isEqualTo((byte) 2);
        assertThat(saved.isActive()).isTrue();

        verify(passwordEncoder).encode("password1");
        verify(jwtService).generateToken(saved);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest request = new RegisterRequest(
                "Test Student", "student@example.com", "password1",
                "R001", "CSE", 2);

        when(userRepository.existsByEmail("student@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(EmailTakenException.class)
                .hasMessageContaining("student@example.com");

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void registerRejectsDuplicateRollNumber() {
        RegisterRequest request = new RegisterRequest(
                "Test Student", "student@example.com", "password1",
                "R001", "CSE", 2);

        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(userRepository.existsByRollNumber("R001")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(RollNumberTakenException.class)
                .hasMessageContaining("R001");

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any());
    }

    // ------------------------------------------------------------------ //
    //  Login                                                              //
    // ------------------------------------------------------------------ //

    @Test
    void loginReturnsTokenForValidCredentials() {
        User user = activeStudent();
        UserDto expectedUser = userDto(user);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password1", user.getPasswordHash())).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");
        when(jwtService.getExpiryMillis()).thenReturn(EXPIRY_MILLIS);
        when(userMapper.toDto(user)).thenReturn(expectedUser);

        AuthResponse response = authService.login(
                new LoginRequest(" Student@Example.COM ", "password1"));

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(86_400L);
        assertThat(response.user()).isEqualTo(expectedUser);
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = activeStudent();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", user.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("student@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(jwtService, never()).generateToken(any(User.class));
    }

    @Test
    void loginRejectsInactiveUser() {
        User user = activeStudent();
        user.setActive(false);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("student@example.com", "password1")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(passwordEncoder, never()).matches(any(), any());
        verify(jwtService, never()).generateToken(any(User.class));
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private User activeStudent() {
        User user = new User();
        user.setId(7L);
        user.setName("Test Student");
        user.setEmail("student@example.com");
        user.setPasswordHash("encoded-password");
        user.setRole(Role.STUDENT);
        user.setRollNumber("R001");
        user.setDepartment("CSE");
        user.setYearOfStudy((byte) 2);
        user.setActive(true);
        return user;
    }

    private UserDto userDto(User user) {
        return new UserDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getRollNumber(),
                user.getDepartment(),
                user.getYearOfStudy().intValue(),
                user.isActive(),
                List.of());
    }
}
