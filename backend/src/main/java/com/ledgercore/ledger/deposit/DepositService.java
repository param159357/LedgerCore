package com.ledgercore.ledger.deposit;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountRepository;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.LedgerErrorCodes;
import com.ledgercore.ledger.LedgerProperties;
import com.ledgercore.ledger.LedgerRepository;
import com.ledgercore.ledger.PostingRequest;
import com.ledgercore.ledger.PostingResult;
import com.ledgercore.ledger.PostingWorkflow;
import com.ledgercore.ledger.TransactionType;

/**
 * Admin deposit: DEBIT SYS_FUNDING, CREDIT a customer account, in the C9 shape:
 * <pre>
 * deposit()                          NOT transactional itself
 *  ├─ tx.execute(...)                one DB transaction
 *  │   1. validation (limit, account exists, is CUSTOMER)   → thrown, nothing written
 *  │   2. PostingWorkflow.postAndAudit                      → Posted / Rejected, audited, COMMIT
 *  └─ catch, AFTER the transaction has ended → PostingWorkflow.afterFailure (translate + audit)
 * </pre>
 * The {@code Idempotency-Key} is stored on the transaction; a second posting with the same key
 * → 409 {@code DUPLICATE_POSTING}. Replaying the first response comes with Day 5.
 */
@Service
public class DepositService {

    static final String SYS_FUNDING = "SYS_FUNDING";

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final LedgerProperties properties;
    private final PostingWorkflow workflow;
    private final TransactionTemplate tx;

    public DepositService(AccountRepository accounts, LedgerRepository ledger, LedgerProperties properties,
                          PostingWorkflow workflow, PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.properties = properties;
        this.workflow = workflow;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public PostingResult deposit(UUID adminId, DepositRequest request, String idempotencyKey) {
        try {
            return tx.execute(status -> post(adminId, request, idempotencyKey));
        } catch (RuntimeException e) {
            throw workflow.afterFailure(e, adminId, TransactionType.DEPOSIT, request.accountId());
        }
    }

    private PostingResult post(UUID adminId, DepositRequest request, String idempotencyKey) {
        properties.requireWithinLimit(request.amountPaise());
        Account destination = accounts.findById(request.accountId())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));
        if (destination.isSystem()) {
            throw new BusinessRuleException(LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT,
                    "Deposits can only be made into customer accounts.");
        }
        UUID funding = ledger.findSystemAccountId(SYS_FUNDING)
                .orElseThrow(() -> new IllegalStateException("SYS_FUNDING account is missing"));
        return workflow.postAndAudit(new PostingRequest(TransactionType.DEPOSIT, funding, destination.getId(),
                request.amountPaise(), adminId, idempotencyKey, request.description(), null), destination.getId());
    }
}
