package com.ledgercore.ledger;

import java.time.Instant;
import java.util.UUID;

/** Read model of a {@code journal_entries} row (JDBC, read-only). */
public record JournalEntryView(UUID id, UUID transactionId, UUID accountId, EntryDirection direction,
                               long amountPaise, Instant createdAt) {
}
