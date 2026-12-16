package com.ledgercore.ledger.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ledgercore.ledger.JournalEntryView;
import com.ledgercore.ledger.TransactionType;
import com.ledgercore.ledger.TransactionView;

/** A posted transaction with its two journal legs. The idempotency key and initiator are not exposed. */
public record TransactionResponse(UUID id, String reference, TransactionType type, String status, long amountPaise,
                                  String currency, UUID sourceAccountId, UUID destinationAccountId,
                                  UUID reversesTransactionId, String description, Instant createdAt,
                                  List<JournalEntryResponse> entries) {

    public static TransactionResponse from(TransactionView t, List<JournalEntryView> entries) {
        return new TransactionResponse(t.id(), t.reference(), t.type(), t.status(), t.amountPaise(), t.currency(),
                t.sourceAccountId(), t.destinationAccountId(), t.reversesTransactionId(), t.description(),
                t.createdAt(), entries.stream().map(JournalEntryResponse::from).toList());
    }
}
