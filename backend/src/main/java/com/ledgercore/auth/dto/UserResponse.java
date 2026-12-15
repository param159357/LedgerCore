package com.ledgercore.auth.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.user.Role;
import com.ledgercore.user.User;

/** Public view of a user. Never contains the password hash. */
public record UserResponse(UUID id, String email, String fullName, Role role, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getCreatedAt());
    }
}
