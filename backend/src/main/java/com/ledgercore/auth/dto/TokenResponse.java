package com.ledgercore.auth.dto;

/** Login result (C8). {@code expiresIn} is in seconds, like OAuth2's token response. */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
}
