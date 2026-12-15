package com.ledgercore.auth.security;

import java.util.Base64;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * JWT settings (decision D12), bound from {@code ledgercore.jwt.*}.
 * <p>
 * The constructor fails if the secret is missing, not Base64, or shorter than 256 bits. That makes
 * application startup fail fast (master plan C11) instead of signing tokens with a weak key.
 * HS256 needs a key at least as long as its 256-bit hash output.
 *
 * @param secret     Base64-encoded HMAC key, at least 32 bytes after decoding
 * @param ttlMinutes access-token lifetime, 1–60 minutes (default 15)
 * @param issuer     the {@code iss} claim we write and require
 */
@Validated
@ConfigurationProperties("ledgercore.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @Min(1) @Max(60) int ttlMinutes,
        @NotBlank String issuer) {

    public static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("ledgercore.jwt.secret (LEDGERCORE_JWT_SECRET) must be set");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("ledgercore.jwt.secret (LEDGERCORE_JWT_SECRET) must be Base64");
        }
        if (key.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("ledgercore.jwt.secret (LEDGERCORE_JWT_SECRET) must decode to at least "
                    + MIN_SECRET_BYTES + " bytes (256 bits), got " + key.length);
        }
        if (ttlMinutes < 1 || ttlMinutes > 60) {
            throw new IllegalArgumentException("ledgercore.jwt.ttl-minutes must be between 1 and 60");
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "ledgercore";
        }
    }

    public byte[] secretBytes() {
        return Base64.getDecoder().decode(secret.trim());
    }

    /** Never print the secret, e.g. in a startup failure report. */
    @Override
    public String toString() {
        return "JwtProperties[secret=***, ttlMinutes=" + ttlMinutes + ", issuer=" + issuer + "]";
    }
}
