package com.ledgercore.transaction;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.ledgercore.ledger.PostingResult;
import com.ledgercore.ledger.PostingWorkflow;
import com.ledgercore.ledger.TransactionType;

/**
 * Entry point for customer money movement (C9). Deliberately NOT {@code @Transactional}:
 * <ul>
 *   <li>it calls the {@code @Transactional} services through their proxies, so each call is exactly
 *       one database transaction;</li>
 *   <li>its catch block runs AFTER that transaction has rolled back, so rejections (422) and failures
 *       (500) are audited in a NEW transaction and survive the rollback;</li>
 *   <li>Day 5 adds the deadlock/serialization retry loop here: retries must wrap the WHOLE
 *       transaction, never run inside it (C5).</li>
 * </ul>
 */
@Service
public class TransferFacade {

    private final TransferService transfers;
    private final WithdrawalService withdrawals;
    private final PostingWorkflow workflow;

    public TransferFacade(TransferService transfers, WithdrawalService withdrawals, PostingWorkflow workflow) {
        this.transfers = transfers;
        this.withdrawals = withdrawals;
        this.workflow = workflow;
    }

    public PostingResult transfer(UUID userId, TransferRequest request, String idempotencyKey) {
        try {
            return transfers.execute(userId, request, idempotencyKey);
        } catch (RuntimeException e) {
            throw workflow.afterFailure(e, userId, TransactionType.TRANSFER, request.sourceAccountId());
        }
    }

    public PostingResult withdraw(UUID userId, WithdrawalRequest request, String idempotencyKey) {
        try {
            return withdrawals.execute(userId, request, idempotencyKey);
        } catch (RuntimeException e) {
            throw workflow.afterFailure(e, userId, TransactionType.WITHDRAWAL, request.accountId());
        }
    }
}
