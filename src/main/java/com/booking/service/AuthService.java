package com.booking.service;

import com.booking.domain.User;
import com.booking.dto.LoginRequest;
import com.booking.dto.RegisterRequest;
import com.booking.dto.TokenResponse;
import com.booking.dto.UserResponse;
import com.booking.exception.ConflictException;
import com.booking.exception.InvalidCredentialsException;
import com.booking.mapper.UserMapper;
import com.booking.repository.UserRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final UserMapper mapper;

    /** Compared against when the email is unknown, so both failure paths take about as long. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService,
                       UserMapper mapper) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.mapper = mapper;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /** Self-registration always creates a CUSTOMER; roles can't be chosen by the caller. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("Email %s is already registered.".formatted(email));
        }
        User user = new User(email, passwordEncoder.encode(request.password()),
                request.firstName().trim(), request.lastName().trim());
        user.setPhone(request.phone());
        return mapper.toResponse(users.save(user));
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        Optional<User> user = users.findByEmail(normalize(request.email()));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return tokenService.issue(user.get());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
