package com.ledgercore.common.web;

/** The {@code Idempotency-Key} request header (C7). Required on every money-moving POST. */
public final class IdempotencyKey {

    public static final String HEADER = "Idempotency-Key";
    /** 1–100 characters of {@code [A-Za-z0-9_-]}. */
    public static final String PATTERN = "[A-Za-z0-9_-]{1,100}";

    private IdempotencyKey() {
    }
}
