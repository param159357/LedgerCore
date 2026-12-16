package com.ledgercore.auth.security;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reads the caller's identity from the VALIDATED JWT (Module 1: never trust a user ID sent by the
 * client). Controllers take {@code @AuthenticationPrincipal Jwt jwt} and call {@link #id(Jwt)}.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** The {@code sub} claim, which {@link JwtService} sets to the user's UUID. */
    public static UUID id(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new IllegalStateException("No authenticated JWT; the endpoint must require authentication");
        }
        return UUID.fromString(jwt.getSubject());
    }

    /** {@code true} if the validated token carries {@code role = ADMIN}. */
    public static boolean isAdmin(Jwt jwt) {
        return jwt != null && "ADMIN".equals(jwt.getClaimAsString(JwtService.ROLE_CLAIM));
    }
}
