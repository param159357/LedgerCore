package com.ledgercore.ledger.deposit;

import com.ledgercore.ledger.dto.TransactionResponse;

/** What a deposit produced. A rejection is a RESULT (already committed with its audit row), not an exception. */
public sealed interface DepositResult {

    record Posted(TransactionResponse transaction) implements DepositResult {
    }

    record Rejected(String code, String message) implements DepositResult {
    }
}
