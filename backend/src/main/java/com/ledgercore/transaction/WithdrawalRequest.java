package com.ledgercore.transaction;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** {@code POST /withdrawals}: debit one of my accounts, credit SYS_PAYOUT. */
public record WithdrawalRequest(
        @NotNull UUID accountId,
        @NotNull @Positive Long amountPaise,
        @Size(max = 255) String description) {
}
