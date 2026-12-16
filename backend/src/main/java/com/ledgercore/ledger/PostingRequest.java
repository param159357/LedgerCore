package com.ledgercore.ledger;

import java.util.Objects;
import java.util.UUID;

/**
 * What to post (C4). There is deliberately no "legs" field: the legs are DERIVED by
 * {@link LedgerPostingService} as DEBIT source / CREDIT destination, both {@code amountPaise}, so no
 * caller can ask for three legs, mismatched amounts or swapped directions. The database enforces the
 * same shape (C6.2), but this makes the wrong request impossible to even write in Java.
 */
public record PostingRequest(
        TransactionType type,
        UUID sourceAccountId,
        UUID destinationAccountId,
        long amountPaise,
        UUID initiatedBy,
        String idempotencyKey,
        String description,
        UUID reversesTransactionId) {

    public PostingRequest {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(sourceAccountId, "sourceAccountId");
        Objects.requireNonNull(destinationAccountId, "destinationAccountId");
        Objects.requireNonNull(initiatedBy, "initiatedBy");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("amountPaise must be positive");
        }
        if (sourceAccountId.equals(destinationAccountId)) {
            throw new IllegalArgumentException("source and destination must differ");
        }
        if (idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new IllegalArgumentException("idempotencyKey must be 1–100 characters");
        }
        if ((type == TransactionType.REVERSAL) != (reversesTransactionId != null)) {
            throw new IllegalArgumentException("reversesTransactionId is required for, and only for, a REVERSAL");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("description must be at most 255 characters");
        }
    }
}
