package com.ledgercore.account.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountStatus;

/** A customer's view of their own account. */
public record AccountResponse(UUID id, String accountNumber, String currency, AccountStatus status,
                              long balancePaise, Instant createdAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getAccountNumber(), a.getCurrency(), a.getStatus(),
                a.getBalancePaise(), a.getCreatedAt());
    }
}
