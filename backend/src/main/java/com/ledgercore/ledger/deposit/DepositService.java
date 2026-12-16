package com.ledgercore.ledger.deposit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountRepository;
import com.ledgercore.audit.AuditAction;
import com.ledgercore.audit.AuditService;
import com.ledgercore.common.exception.ApiException;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.LedgerErrorCodes;
import com.ledgercore.ledger.LedgerExceptionTranslator;
import com.ledgercore.ledger.LedgerPostingService;
import com.ledgercore.ledger.LedgerProperties;
import com.ledgercore.ledger.LedgerRepository;
import com.ledgercore.ledger.PostingOutcome;
import com.ledgercore.ledger.PostingRequest;
import com.ledgercore.ledger.TransactionType;
import com.ledgercore.ledger.dto.TransactionResponse;

/**
 * Admin deposit (Day 3): DEBIT SYS_FUNDING, CREDIT a customer account. Follows the C9 shape that
 * transfers and withdrawals reuse on Day 4:
 * <pre>
 * deposit()                          NOT transactional itself
 *  ├─ tx.execute(...)                one DB transaction
 *  │   1. validation (limit, account exists, is CUSTOMER)   → thrown, nothing written
 *  │   2. LedgerPostingService.post(...)
 *  │        Posted   → audit TRANSACTION_POSTED   → COMMIT
 *  │        Rejected → audit TRANSACTION_REJECTED → COMMIT (returned, not thrown)
 *  └─ catch, AFTER the transaction has ended:
 *       translate DB errors (LC00x, 23505, 23514) → domain exceptions
 *       422 → AuditService.recordRejection (new transaction)
 *       404 / 409 → not audited
 *       anything else → AuditService.recordFailure (new transaction)
 * </pre>
 * The {@code Idempotency-Key} is stored on the transaction, whose
 * {@code UNIQUE (initiated_by_user_id, idempotency_key)} stops a second posting with the same key
 * (409 {@code DUPLICATE_POSTING}). Replaying the first response comes with Day 5.
 */
@Service
public class DepositService {

    static final String OPERATION = "DEPOSIT";
    static final String SYS_FUNDING = "SYS_FUNDING";

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final LedgerPostingService posting;
    private final LedgerProperties properties;
    private final AuditService audit;
    private final LedgerExceptionTranslator translator;
    private final TransactionTemplate tx;

    public DepositService(AccountRepository accounts, LedgerRepository ledger, LedgerPostingService posting,
                          LedgerProperties properties, AuditService audit, LedgerExceptionTranslator translator,
                          PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.posting = posting;
        this.properties = properties;
        this.audit = audit;
        this.translator = translator;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public DepositResult deposit(UUID adminId, DepositRequest request, String idempotencyKey) {
        try {
            return tx.execute(status -> post(adminId, request, idempotencyKey));
        } catch (RuntimeException e) {
            RuntimeException translated = translator.translate(e);
            if (translated instanceof BusinessRuleException rejection) {
                audit.recordRejection(adminId, OPERATION, rejection.getCode(), "ACCOUNT", request.accountId());
            } else if (!(translated instanceof ApiException)) {
                audit.recordFailure(adminId, OPERATION, translated, "ACCOUNT", request.accountId());
            }
            throw translated;
        }
    }

    private DepositResult post(UUID adminId, DepositRequest request, String idempotencyKey) {
        long amount = request.amountPaise();
        properties.requireWithinLimit(amount);
        Account destination = accounts.findById(request.accountId())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));
        if (destination.isSystem()) {
            throw new BusinessRuleException(LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT,
                    "Deposits can only be made into customer accounts.");
        }
        UUID funding = ledger.findSystemAccountId(SYS_FUNDING)
                .orElseThrow(() -> new IllegalStateException("SYS_FUNDING account is missing"));

        PostingOutcome outcome = posting.post(new PostingRequest(TransactionType.DEPOSIT, funding,
                destination.getId(), amount, adminId, idempotencyKey, request.description(), null));

        return switch (outcome) {
            case PostingOutcome.Posted posted -> {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("type", TransactionType.DEPOSIT.name());
                details.put("reference", posted.reference());
                details.put("amountPaise", amount);
                audit.record(adminId, AuditAction.TRANSACTION_POSTED, "TRANSACTION", posted.transactionId(), details);
                TransactionResponse body = TransactionResponse.from(
                        ledger.findTransaction(posted.transactionId()).orElseThrow(),
                        ledger.findEntries(posted.transactionId()));
                yield new DepositResult.Posted(body);
            }
            case PostingOutcome.Rejected rejected -> {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("operation", OPERATION);
                details.put("code", rejected.code());
                details.put("amountPaise", amount);
                audit.record(adminId, AuditAction.TRANSACTION_REJECTED, "ACCOUNT", destination.getId(), details);
                yield new DepositResult.Rejected(rejected.code(), rejected.message());
            }
        };
    }
}
