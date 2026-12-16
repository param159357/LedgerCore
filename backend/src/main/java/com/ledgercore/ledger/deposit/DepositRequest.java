package com.ledgercore.ledger.deposit;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Admin deposit: fund a customer account from SYS_FUNDING. Money is integer paise only. */
public record DepositRequest(
        @NotNull UUID accountId,
        @NotNull @Positive Long amountPaise,
        @Size(max = 255) String description) {
}
