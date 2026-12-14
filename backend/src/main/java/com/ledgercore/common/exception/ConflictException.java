package com.ledgercore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * The request conflicts with the current state → 409.
 * Examples (later days): IDEMPOTENCY_KEY_REUSED, ALREADY_REVERSED, EMAIL_ALREADY_REGISTERED.
 */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
