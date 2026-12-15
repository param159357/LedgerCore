package com.ledgercore.auth.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Other security settings, bound from {@code ledgercore.security.*}.
 *
 * @param bcryptStrength      BCrypt work factor (log2 rounds). 12 in production; tests lower it for speed.
 * @param corsAllowedOrigins  origins allowed to call the API from a browser (the dashboard, Day 9)
 */
@Validated
@ConfigurationProperties("ledgercore.security")
public record SecurityProperties(
        @Min(4) @Max(16) int bcryptStrength,
        List<String> corsAllowedOrigins) {

    public SecurityProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
    }
}
