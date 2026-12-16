package com.ledgercore.ledger;

/** Money-movement types (decision D4). The database CHECK and the C6.1 trigger use the same names. */
public enum TransactionType {
    /** Admin funds a customer: DEBIT SYS_FUNDING, CREDIT customer. */
    DEPOSIT,
    /** Customer to customer: DEBIT source, CREDIT destination. */
    TRANSFER,
    /** Customer cash-out: DEBIT customer, CREDIT SYS_PAYOUT. */
    WITHDRAWAL,
    /** Mirror of an original: source and destination swapped, same amount. */
    REVERSAL
}
