package com.ledgercore.ledger;

/**
 * The database refused a write that the application should never have attempted (LC001–LC003,
 * LC005–LC008). This is a bug, not a client error: it becomes a generic 500 and is logged in full.
 */
public class LedgerIntegrityException extends RuntimeException {

    private final String sqlState;

    public LedgerIntegrityException(String sqlState, Throwable cause) {
        super("Ledger integrity rule " + sqlState + " rejected a write", cause);
        this.sqlState = sqlState;
    }

    public String getSqlState() {
        return sqlState;
    }
}
