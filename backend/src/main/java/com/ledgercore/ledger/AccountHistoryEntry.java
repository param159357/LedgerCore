package com.ledgercore.ledger;

import java.time.Instant;
import java.util.UUID;

/** One line of an account statement: a transaction seen from one account's side. */
public record AccountHistoryEntry(UUID transactionId, String reference, TransactionType type, EntryDirection direction,
                                  long amountPaise, UUID counterpartyAccountId, String description,
                                  Instant createdAt) {
}
