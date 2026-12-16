package com.ledgercore.ledger;

import java.util.UUID;

/**
 * Result of {@link LedgerPostingService#post}. Business rejections found AFTER locking (frozen
 * account, insufficient funds) are RETURNED, not thrown (C9): a {@code RuntimeException} leaving a
 * transactional method rolls everything back, which would also erase the audit row (and, from Day 5,
 * the stored 422 idempotency response) that must commit with the rejection.
 */
public sealed interface PostingOutcome {

    record Posted(UUID transactionId, String reference) implements PostingOutcome {
    }

    record Rejected(String code, String message) implements PostingOutcome {
    }
}
