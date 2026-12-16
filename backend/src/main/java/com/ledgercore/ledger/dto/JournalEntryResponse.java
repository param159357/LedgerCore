package com.ledgercore.ledger.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.ledger.EntryDirection;
import com.ledgercore.ledger.JournalEntryView;

public record JournalEntryResponse(UUID id, UUID accountId, EntryDirection direction, long amountPaise,
                                   Instant createdAt) {

    public static JournalEntryResponse from(JournalEntryView e) {
        return new JournalEntryResponse(e.id(), e.accountId(), e.direction(), e.amountPaise(), e.createdAt());
    }
}
