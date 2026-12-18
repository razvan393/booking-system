package com.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.booking.domain.User;
import com.booking.domain.UserRole;
import com.booking.dto.LoginRequest;
import com.booking.dto.RegisterRequest;
import com.booking.dto.TokenResponse;
import com.booking.dto.UserResponse;
import com.booking.exception.ConflictException;
import com.booking.exception.InvalidCredentialsException;
import com.booking.mapper.UserMapper;
import com.booking.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository users;
    @Mock PasswordEncoder passwordEncoder;
    @Mock TokenService tokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode("dummy-password-for-timing")).thenReturn("dummy-hash");
        authService = new AuthService(users, passwordEncoder, tokenService, new UserMapper());
    }

    @Test
    void register_withNewEmail_shouldSaveCustomerWithHashedPasswordAndNormalizedEmail() {
        when(users.existsByEmail("ana@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret-pass")).thenReturn("bcrypt-hash");
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });

        UserResponse response = authService.register(
                new RegisterRequest("  Ana@Example.com ", "secret-pass", "Ana", "Pop", "+40700000000"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("ana@example.com");
        assertThat(saved.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(saved.getRole()).isEqualTo(UserRole.CUSTOMER);
        assertThat(saved.getPhone()).isEqualTo("+40700000000");
        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.email()).isEqualTo("ana@example.com");
    }

    @Test
    void register_withTakenEmail_shouldThrowConflictAndNotSave() {
        when(users.existsByEmail("ana@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("ana@example.com", "secret-pass", "Ana", "Pop", null)))
                .isInstanceOf(ConflictException.class);
        verify(users, never()).save(any());
    }

    @Test
    void login_withCorrectPassword_shouldIssueToken() {
        User user = new User("ana@example.com", "bcrypt-hash", "Ana", "Pop");
        TokenResponse token = new TokenResponse("jwt", "Bearer", 3600);
        when(users.findByEmail("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret-pass", "bcrypt-hash")).thenReturn(true);
        when(tokenService.issue(user)).thenReturn(token);

        assertThat(authService.login(new LoginRequest("ANA@example.com", "secret-pass"))).isEqualTo(token);
    }

    @Test
    void login_withWrongPassword_shouldThrowInvalidCredentials() {
        User user = new User("ana@example.com", "bcrypt-hash", "Ana", "Pop");
        when(users.findByEmail("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "bcrypt-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("ana@example.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(tokenService, never()).issue(any());
    }

    @Test
    void login_withUnknownEmail_shouldStillCheckPasswordThenThrow() {
        when(users.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost@example.com", "whatever")))
                .isInstanceOf(InvalidCredentialsException.class);
        // Runs BCrypt anyway so response time doesn't reveal whether the email exists.
        verify(passwordEncoder).matches("whatever", "dummy-hash");
    }
}
