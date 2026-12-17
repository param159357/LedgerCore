package com.ledgercore.transaction;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.account.AccountAccessService;
import com.ledgercore.common.web.PageResponse;
import com.ledgercore.ledger.LedgerRepository;
import com.ledgercore.ledger.TransactionType;
import com.ledgercore.transaction.dto.AccountTransactionResponse;
import com.ledgercore.transaction.dto.AdminTransactionResponse;

@Service
public class TransactionHistoryService {

    private final AccountAccessService access;
    private final LedgerRepository ledger;

    public TransactionHistoryService(AccountAccessService access, LedgerRepository ledger) {
        this.access = access;
        this.ledger = ledger;
    }

    /** My account's statement, newest first. Not my account → 404 (D11). */
    @Transactional(readOnly = true)
    public PageResponse<AccountTransactionResponse> accountHistory(UUID accountId, UUID userId, int page, int size) {
        access.requireOwned(accountId, userId);
        long offset = (long) page * size;
        var rows = ledger.findAccountHistory(accountId, size, offset);
        return PageResponse.of(new PageImpl<>(rows, PageRequest.of(page, size), ledger.countAccountHistory(accountId)),
                AccountTransactionResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminTransactionResponse> search(TransactionType type, UUID accountId, Instant from, Instant to,
                                                         int page, int size) {
        long offset = (long) page * size;
        var rows = ledger.searchTransactions(type, accountId, from, to, size, offset);
        return PageResponse.of(new PageImpl<>(rows, PageRequest.of(page, size),
                ledger.countTransactions(type, accountId, from, to)), AdminTransactionResponse::from);
    }
}
