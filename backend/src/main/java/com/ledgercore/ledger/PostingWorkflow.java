package com.ledgercore.ledger;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.audit.AuditAction;
import com.ledgercore.audit.AuditService;
import com.ledgercore.common.exception.ApiException;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.ledger.dto.TransactionResponse;

/**
 * The two halves of the C9 flow that deposits, transfers and withdrawals share.
 * <ul>
 *   <li>{@link #postAndAudit} runs INSIDE the money-moving transaction: post, then write
 *       {@code TRANSACTION_POSTED} or {@code TRANSACTION_REJECTED} in the same transaction.</li>
 *   <li>{@link #afterFailure} runs AFTER that transaction has rolled back: translate database errors,
 *       then audit a 422 as {@code TRANSACTION_REJECTED} or anything unexpected as
 *       {@code TRANSACTION_FAILED}, each in its own new transaction. 404 / 409 aren't audited.</li>
 * </ul>
 */
@Service
public class PostingWorkflow {

    private final LedgerPostingService posting;
    private final LedgerRepository ledger;
    private final AuditService audit;
    private final LedgerExceptionTranslator translator;

    public PostingWorkflow(LedgerPostingService posting, LedgerRepository ledger, AuditService audit,
                           LedgerExceptionTranslator translator) {
        this.posting = posting;
        this.ledger = ledger;
        this.audit = audit;
        this.translator = translator;
    }

    /**
     * @param rejectionEntityId the account a rejection is recorded against (the customer's account)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PostingResult postAndAudit(PostingRequest request, UUID rejectionEntityId) {
        PostingOutcome outcome = posting.post(request);
        return switch (outcome) {
            case PostingOutcome.Posted posted -> {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("type", request.type().name());
                details.put("reference", posted.reference());
                details.put("amountPaise", request.amountPaise());
                audit.record(request.initiatedBy(), AuditAction.TRANSACTION_POSTED, "TRANSACTION",
                        posted.transactionId(), details);
                yield new PostingResult.Posted(TransactionResponse.from(
                        ledger.findTransaction(posted.transactionId()).orElseThrow(),
                        ledger.findEntries(posted.transactionId())));
            }
            case PostingOutcome.Rejected rejected -> {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("operation", request.type().name());
                details.put("code", rejected.code());
                details.put("amountPaise", request.amountPaise());
                audit.record(request.initiatedBy(), AuditAction.TRANSACTION_REJECTED, "ACCOUNT",
                        rejectionEntityId, details);
                yield new PostingResult.Rejected(rejected.code(), rejected.message());
            }
        };
    }

    /** Call from a catch block OUTSIDE the transaction; returns the exception to rethrow. */
    public RuntimeException afterFailure(RuntimeException error, UUID actor, TransactionType operation, UUID accountId) {
        RuntimeException translated = translator.translate(error);
        if (translated instanceof BusinessRuleException rejection) {
            audit.recordRejection(actor, operation.name(), rejection.getCode(), "ACCOUNT", accountId);
        } else if (!(translated instanceof ApiException)) {
            audit.recordFailure(actor, operation.name(), translated, "ACCOUNT", accountId);
        }
        return translated;
    }
}
