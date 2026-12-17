package com.ledgercore.transaction;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountAccessService;
import com.ledgercore.account.AccountRepository;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.LedgerErrorCodes;
import com.ledgercore.ledger.LedgerProperties;
import com.ledgercore.ledger.PostingRequest;
import com.ledgercore.ledger.PostingResult;
import com.ledgercore.ledger.PostingWorkflow;
import com.ledgercore.ledger.TransactionType;

/**
 * One transfer = one database transaction (C9 steps 1, 2, 4, 6; idempotency is Day 5).
 * <ol>
 *   <li>Business validation: amount within the limit, destination exists, is a CUSTOMER account and
 *       isn't the source → thrown 422 / 404, nothing written.</li>
 *   <li>The source must be the caller's → 404 otherwise (D11).</li>
 *   <li>{@link PostingWorkflow#postAndAudit}: lock both accounts in id order, check ACTIVE + funds on the
 *       locked rows, post, audit. A rejection after locking is RETURNED so its audit row commits.</li>
 * </ol>
 * Called only through {@link TransferFacade}, which is a DIFFERENT bean: the call goes through the
 * Spring proxy, so {@code @Transactional} really starts a transaction. (A call from inside this class
 * would skip the proxy and run with no transaction at all.)
 */
@Service
public class TransferService {

    private final AccountRepository accounts;
    private final AccountAccessService access;
    private final LedgerProperties properties;
    private final PostingWorkflow workflow;

    public TransferService(AccountRepository accounts, AccountAccessService access, LedgerProperties properties,
                           PostingWorkflow workflow) {
        this.accounts = accounts;
        this.access = access;
        this.properties = properties;
        this.workflow = workflow;
    }

    @Transactional
    public PostingResult execute(UUID userId, TransferRequest request, String idempotencyKey) {
        properties.requireWithinLimit(request.amountPaise());
        Account source = access.requireOwned(request.sourceAccountId(), userId);
        Account destination = findDestination(request);
        if (destination.isSystem()) {
            throw new BusinessRuleException(LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT,
                    "Transfers can only go to customer accounts.");
        }
        if (destination.getId().equals(source.getId())) {
            throw new BusinessRuleException(LedgerErrorCodes.SAME_ACCOUNT,
                    "Source and destination must be different accounts.");
        }
        return workflow.postAndAudit(new PostingRequest(TransactionType.TRANSFER, source.getId(), destination.getId(),
                request.amountPaise(), userId, idempotencyKey, request.description(), null), source.getId());
    }

    /** Another user's account is a valid destination (that's what a transfer is); unknown → 404. */
    private Account findDestination(TransferRequest request) {
        return (request.destinationAccountId() != null
                ? accounts.findById(request.destinationAccountId())
                : accounts.findByAccountNumber(request.destinationAccountNumber()))
                .orElseThrow(() -> new ResourceNotFoundException("Destination account not found."));
    }
}
