package com.ledgercore.account.dto;

import java.util.UUID;

import com.ledgercore.account.Account;
import com.ledgercore.common.money.Money;

/**
 * Balance from the projection (C8). {@code balancePaise} is the value clients compute with;
 * {@code balanceFormatted} (e.g. "₹1,23,456.78") is for display only.
 */
public record BalanceResponse(UUID accountId, String accountNumber, String currency, long balancePaise,
                              String balanceFormatted) {

    public static BalanceResponse from(Account a) {
        return new BalanceResponse(a.getId(), a.getAccountNumber(), a.getCurrency(), a.getBalancePaise(),
                Money.format(a.getBalancePaise()));
    }
}
