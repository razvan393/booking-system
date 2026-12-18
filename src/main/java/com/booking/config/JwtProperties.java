package com.booking.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code booking.jwt.*} from application.yml. */
@ConfigurationProperties(prefix = "booking.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {

    public JwtProperties {
        Objects.requireNonNull(secret, "booking.jwt.secret must be set");
        Objects.requireNonNull(issuer, "booking.jwt.issuer must be set");
        Objects.requireNonNull(ttl, "booking.jwt.ttl must be set");
        // HS256 needs a key of at least 256 bits.
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("booking.jwt.secret must be at least 32 bytes");
        }
    }
}
