package com.ledgercore.ledger;

/** Stable API error codes (D13) produced by the ledger. */
public final class LedgerErrorCodes {

    public static final String INSUFFICIENT_FUNDS = "INSUFFICIENT_FUNDS";
    public static final String ACCOUNT_NOT_ACTIVE = "ACCOUNT_NOT_ACTIVE";
    public static final String CURRENCY_MISMATCH = "CURRENCY_MISMATCH";
    public static final String AMOUNT_OVER_LIMIT = "AMOUNT_OVER_LIMIT";
    public static final String NOT_A_CUSTOMER_ACCOUNT = "NOT_A_CUSTOMER_ACCOUNT";
    public static final String SAME_ACCOUNT = "SAME_ACCOUNT";
    /** LC004 reached the database: an application check is missing (logged at ERROR). */
    public static final String LEDGER_RULE_VIOLATION = "LEDGER_RULE_VIOLATION";
    public static final String ALREADY_REVERSED = "ALREADY_REVERSED";
    /** Day 3–4: the same Idempotency-Key was used for a second posting. Day 5 replaces this with a replay. */
    public static final String DUPLICATE_POSTING = "DUPLICATE_POSTING";

    private LedgerErrorCodes() {
    }
}
