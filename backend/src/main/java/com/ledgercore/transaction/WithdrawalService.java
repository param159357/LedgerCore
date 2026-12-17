package com.ledgercore.transaction;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountAccessService;
import com.ledgercore.ledger.LedgerProperties;
import com.ledgercore.ledger.LedgerRepository;
import com.ledgercore.ledger.PostingRequest;
import com.ledgercore.ledger.PostingResult;
import com.ledgercore.ledger.PostingWorkflow;
import com.ledgercore.ledger.TransactionType;

/** One withdrawal = one database transaction: DEBIT my account, CREDIT SYS_PAYOUT (D4). Same shape as transfers. */
@Service
public class WithdrawalService {

    static final String SYS_PAYOUT = "SYS_PAYOUT";

    private final AccountAccessService access;
    private final LedgerRepository ledger;
    private final LedgerProperties properties;
    private final PostingWorkflow workflow;

    public WithdrawalService(AccountAccessService access, LedgerRepository ledger, LedgerProperties properties,
                             PostingWorkflow workflow) {
        this.access = access;
        this.ledger = ledger;
        this.properties = properties;
        this.workflow = workflow;
    }

    @Transactional
    public PostingResult execute(UUID userId, WithdrawalRequest request, String idempotencyKey) {
        properties.requireWithinLimit(request.amountPaise());
        Account source = access.requireOwned(request.accountId(), userId);
        UUID payout = ledger.findSystemAccountId(SYS_PAYOUT)
                .orElseThrow(() -> new IllegalStateException("SYS_PAYOUT account is missing"));
        return workflow.postAndAudit(new PostingRequest(TransactionType.WITHDRAWAL, source.getId(), payout,
                request.amountPaise(), userId, idempotencyKey, request.description(), null), source.getId());
    }
}
