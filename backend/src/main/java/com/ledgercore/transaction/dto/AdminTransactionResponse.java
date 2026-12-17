package com.ledgercore.transaction.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.ledger.TransactionType;
import com.ledgercore.ledger.TransactionView;

/** Admin list row: includes who initiated the transaction. */
public record AdminTransactionResponse(UUID id, String reference, TransactionType type, long amountPaise,
                                       String currency, UUID sourceAccountId, UUID destinationAccountId,
                                       UUID initiatedByUserId, UUID reversesTransactionId, String description,
                                       Instant createdAt) {

    public static AdminTransactionResponse from(TransactionView t) {
        return new AdminTransactionResponse(t.id(), t.reference(), t.type(), t.amountPaise(), t.currency(),
                t.sourceAccountId(), t.destinationAccountId(), t.initiatedByUserId(), t.reversesTransactionId(),
                t.description(), t.createdAt());
    }
}
