package com.ledgercore.auth;

import org.springframework.http.HttpStatus;

import com.ledgercore.common.exception.ApiException;

/**
 * Login failed. ONE message for unknown email, wrong password and disabled account, so the
 * response never reveals which emails are registered (no user enumeration).
 */
public class InvalidCredentialsException extends ApiException {

    public static final String CODE = "INVALID_CREDENTIALS";

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, CODE, "Invalid email or password.");
    }
}
