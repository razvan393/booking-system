package com.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.booking.config.JwtProperties;
import com.booking.domain.User;
import com.booking.domain.UserRole;
import com.booking.dto.TokenResponse;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class TokenServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-0123456789";
    private static final JwtProperties PROPERTIES = new JwtProperties(SECRET, "booking-system", Duration.ofHours(1));

    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    private final NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();

    @Test
    void issue_shouldCreateSignedTokenWithUserIdAsSubject() {
        TokenService tokenService = tokenService(Clock.systemUTC());
        User user = new User("ana@example.com", "hash", "Ana", "Pop");
        user.setRole(UserRole.PROVIDER);
        ReflectionTestUtils.setField(user, "id", 42L);

        TokenResponse response = tokenService.issue(user);

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
        Jwt jwt = decoder.decode(response.accessToken());
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@example.com");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PROVIDER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("booking-system");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void issue_withClockInPast_shouldProduceExpiredToken() {
        Clock twoHoursAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        User user = new User("ana@example.com", "hash", "Ana", "Pop");
        ReflectionTestUtils.setField(user, "id", 1L);

        String token = tokenService(twoHoursAgo).issue(user).accessToken();

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void jwtProperties_withShortSecret_shouldBeRejected() {
        assertThatThrownBy(() -> new JwtProperties("too-short", "booking-system", Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private TokenService tokenService(Clock clock) {
        return new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key)), PROPERTIES, clock);
    }
}
