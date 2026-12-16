package com.ledgercore.ledger;

/** A journal leg's side. Sign convention (D3): balance = SUM(credits) − SUM(debits). */
public enum EntryDirection {
    DEBIT,
    CREDIT
}
