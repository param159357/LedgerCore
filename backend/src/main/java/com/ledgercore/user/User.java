package com.ledgercore.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A person who can log in. The column mappings mirror the database grants (C6.6):
 * <ul>
 *   <li>{@code role} and {@code enabled} are {@code insertable = false}: the app role has no INSERT
 *       privilege on them, so the database defaults (USER, true) always apply. The Java fields start
 *       with the same values so the in-memory entity matches the inserted row.</li>
 *   <li>Only {@code full_name}, {@code password_hash} and {@code enabled} are updatable.</li>
 * </ul>
 * ADMIN users are never created through this entity; see {@code AdminBootstrapper}.
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, insertable = false, updatable = false, length = 10)
    private Role role = Role.USER;

    @Column(nullable = false, insertable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {
        // for JPA
    }

    /** A new self-registered user. The email must already be normalised (trimmed, lower-case). */
    public User(String email, String passwordHash, String fullName) {
        this.id = UUID.randomUUID();
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
