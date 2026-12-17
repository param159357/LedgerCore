package com.ledgercore.transaction.dto;

import java.time.Instant;
import java.util.UUID;

import com.ledgercore.ledger.AccountHistoryEntry;
import com.ledgercore.ledger.EntryDirection;
import com.ledgercore.ledger.TransactionType;

/** A statement line: DEBIT = money left this account, CREDIT = money arrived. */
public record AccountTransactionResponse(UUID transactionId, String reference, TransactionType type,
                                         EntryDirection direction, long amountPaise, UUID counterpartyAccountId,
                                         String description, Instant createdAt) {

    public static AccountTransactionResponse from(AccountHistoryEntry e) {
        return new AccountTransactionResponse(e.transactionId(), e.reference(), e.type(), e.direction(),
                e.amountPaise(), e.counterpartyAccountId(), e.description(), e.createdAt());
    }
}
