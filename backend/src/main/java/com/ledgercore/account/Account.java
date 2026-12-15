package com.ledgercore.account;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Account METADATA. Balances are never changed through JPA: from Day 3 the journal trigger owns
 * {@code balance_paise} (C6.3). The mappings mirror the database grants (C6.6, C6.3a):
 * <ul>
 *   <li>Insertable: id, account_number, owner_user_id, currency, version, created_at, updated_at.
 *       Everything else is {@code insertable = false}, so the database defaults apply
 *       (CUSTOMER, no system code, ACTIVE, balance 0, allow_negative false). The Java fields start
 *       with the same values so the entity matches the row it inserted.</li>
 *   <li>Updatable: only status, updated_at and version.</li>
 * </ul>
 * {@code @Version} gives optimistic locking on status changes: two admins changing the same account
 * at once can't silently overwrite each other.
 */
@Entity
@Table(name = "accounts")
public class Account {

    public static final String CURRENCY_INR = "INR";

    @Id
    private UUID id;

    @Column(name = "account_number", nullable = false, updatable = false, length = 20)
    private String accountNumber;

    @Column(name = "owner_user_id", updatable = false)
    private UUID ownerUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, insertable = false, updatable = false, length = 10)
    private AccountType type = AccountType.CUSTOMER;

    @Column(name = "system_code", insertable = false, updatable = false, length = 30)
    private String systemCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, insertable = false, length = 10)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Column(name = "balance_paise", nullable = false, insertable = false, updatable = false)
    private long balancePaise = 0L;

    @Column(name = "allow_negative", nullable = false, insertable = false, updatable = false)
    private boolean allowNegative = false;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
        // for JPA
    }

    /** A new, empty INR customer account. */
    public static Account newCustomerAccount(UUID ownerUserId, String accountNumber) {
        Account a = new Account();
        a.id = UUID.randomUUID();
        a.ownerUserId = ownerUserId;
        a.accountNumber = accountNumber;
        a.currency = CURRENCY_INR;
        Instant now = Instant.now();
        a.createdAt = now;
        a.updatedAt = now;
        return a;
    }

    public void changeStatus(AccountStatus newStatus) {
        this.status = newStatus;
        this.updatedAt = Instant.now();
    }

    public boolean isSystem() {
        return type == AccountType.SYSTEM;
    }

    public boolean isOwnedBy(UUID userId) {
        return ownerUserId != null && ownerUserId.equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public AccountType getType() {
        return type;
    }

    public String getSystemCode() {
        return systemCode;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public long getBalancePaise() {
        return balancePaise;
    }

    public boolean isAllowNegative() {
        return allowNegative;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
