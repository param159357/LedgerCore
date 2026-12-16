package com.ledgercore.ledger;

import java.time.Instant;
import java.util.UUID;

/** Read model of a {@code transactions} row (JDBC, read-only). */
public record TransactionView(UUID id, String reference, TransactionType type, String status, long amountPaise,
                              String currency, UUID sourceAccountId, UUID destinationAccountId,
                              UUID initiatedByUserId, UUID reversesTransactionId, String description,
                              Instant createdAt) {
}
