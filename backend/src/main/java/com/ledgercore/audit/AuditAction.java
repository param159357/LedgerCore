package com.ledgercore.audit;

/**
 * The standard audit actions (master plan C3). Exactly the values of the {@code audit_logs_action_ck}
 * CHECK constraint in V4; {@code AuditActionContractIT} fails if the two ever differ.
 * {@link AuditService} accepts only this enum, so a typo can't create a new "action".
 */
public enum AuditAction {
    /** A posting committed. Written in the posting transaction. */
    TRANSACTION_POSTED,
    /** A business-rule 422 on a money-moving request. The only input of the REPEATED_FAILURES risk rule. */
    TRANSACTION_REJECTED,
    /** An unexpected error rolled a money-moving request back (DB error, lock timeout, bug). */
    TRANSACTION_FAILED,
    ACCOUNT_STATUS_CHANGED,
    BALANCE_CHECK_RUN,
    RECONCILIATION_UPLOADED,
    RISK_EVENT_REVIEWED,
    ADMIN_BOOTSTRAPPED
}
