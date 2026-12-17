package com.ledgercore.account;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Page<Account> findByOwnerUserId(UUID ownerUserId, Pageable pageable);

    Optional<Account> findBySystemCode(String systemCode);

    Optional<Account> findByAccountNumber(String accountNumber);

    /** Admin listing; a null filter means "any". */
    @Query("""
            SELECT a FROM Account a
            WHERE (:status IS NULL OR a.status = :status)
              AND (:type IS NULL OR a.type = :type)
            """)
    Page<Account> search(@Param("status") AccountStatus status, @Param("type") AccountType type, Pageable pageable);
}
