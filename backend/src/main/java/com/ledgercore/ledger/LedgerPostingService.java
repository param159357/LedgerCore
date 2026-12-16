package com.ledgercore.ledger;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.account.Account;
import com.ledgercore.account.AccountStatus;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.PostingOutcome.Posted;
import com.ledgercore.ledger.PostingOutcome.Rejected;

/**
 * The posting engine (C4): the ONLY code that writes {@code transactions} and {@code journal_entries}.
 * <ol>
 *   <li>Lock both accounts, one statement, ordered by id ({@code FOR UPDATE}).</li>
 *   <li>Check ACTIVE status, currency and sufficient funds on the LOCKED values. A failure is returned
 *       as {@link Rejected} (no exception, so the caller's audit row can still commit).</li>
 *   <li>Insert the transaction (the C6.1 trigger validates the type rules), then the DEBIT and CREDIT
 *       legs (C6.2 validates each one; C6.3 updates the balances in the same statement).</li>
 * </ol>
 * At COMMIT the deferred trigger (C6.4) checks exactly two legs with debits = credits = amount.
 * <p>
 * {@code MANDATORY}: posting outside a caller's transaction throws
 * {@code IllegalTransactionStateException}. A posting is never "its own" unit of work; it always
 * commits together with whatever the caller records next to it (audit, later idempotency, outbox).
 */
@Service
public class LedgerPostingService {

    private final LedgerRepository repository;
    private final TransactionReferenceGenerator references;

    public LedgerPostingService(LedgerRepository repository, TransactionReferenceGenerator references) {
        this.repository = repository;
        this.references = references;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PostingOutcome post(PostingRequest req) {
        Map<UUID, LockedAccount> locked = repository
                .lockAccounts(List.of(req.sourceAccountId(), req.destinationAccountId()))
                .stream()
                .collect(Collectors.toMap(LockedAccount::id, Function.identity()));
        LockedAccount source = locked.get(req.sourceAccountId());
        LockedAccount destination = locked.get(req.destinationAccountId());
        if (source == null || destination == null) {
            throw new ResourceNotFoundException("Account not found.");
        }

        if (source.status() != AccountStatus.ACTIVE || destination.status() != AccountStatus.ACTIVE) {
            return new Rejected(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE, "Both accounts must be ACTIVE.");
        }
        String currency = Account.CURRENCY_INR;
        if (!currency.equals(source.currency()) || !currency.equals(destination.currency())) {
            return new Rejected(LedgerErrorCodes.CURRENCY_MISMATCH, "Both accounts must be in " + currency + ".");
        }
        // Exact arithmetic: an overflow throws instead of silently wrapping around.
        long sourceAfter = Math.subtractExact(source.balancePaise(), req.amountPaise());
        Math.addExact(destination.balancePaise(), req.amountPaise());
        if (!source.allowNegative() && sourceAfter < 0) {
            return new Rejected(LedgerErrorCodes.INSUFFICIENT_FUNDS, "Insufficient funds.");
        }

        UUID transactionId = UUID.randomUUID();
        String reference = references.next();
        repository.insertTransaction(transactionId, reference, currency, req);
        repository.insertEntry(transactionId, EntryDirection.DEBIT, req.sourceAccountId(), req.amountPaise());
        repository.insertEntry(transactionId, EntryDirection.CREDIT, req.destinationAccountId(), req.amountPaise());
        return new Posted(transactionId, reference);
    }
}
