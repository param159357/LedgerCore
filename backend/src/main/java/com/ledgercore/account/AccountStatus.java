package com.ledgercore.account;

/** ACTIVE accounts can move money; FROZEN ones can't (reversible); CLOSED is final (D18). */
public enum AccountStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}
