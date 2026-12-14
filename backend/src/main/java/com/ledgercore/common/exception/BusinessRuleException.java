package com.ledgercore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * A request that is well-formed but breaks a business rule → 422 Unprocessable Content.
 * Examples (later days): INSUFFICIENT_FUNDS, ACCOUNT_NOT_ACTIVE, SAME_ACCOUNT.
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }
}
