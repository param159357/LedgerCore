package com.ledgercore.account.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountStatus;
import com.ledgercore.account.AccountType;

/** The admin view: includes owner, type and system code. */
public record AdminAccountResponse(UUID id, String accountNumber, UUID ownerUserId, AccountType type,
                                   String systemCode, String currency, AccountStatus status, long balancePaise,
                                   boolean allowNegative, long version, Instant createdAt, Instant updatedAt) {

    public static AdminAccountResponse from(Account a) {
        return new AdminAccountResponse(a.getId(), a.getAccountNumber(), a.getOwnerUserId(), a.getType(),
                a.getSystemCode(), a.getCurrency(), a.getStatus(), a.getBalancePaise(), a.isAllowNegative(),
                a.getVersion(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
