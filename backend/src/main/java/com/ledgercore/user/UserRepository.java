package com.ledgercore.user;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Emails are stored lower-cased, so callers pass the normalised form. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
