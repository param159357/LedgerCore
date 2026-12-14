package com.ledgercore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected, client-facing errors. Each carries an HTTP status and a stable
 * machine-readable {@code code} (e.g. INSUFFICIENT_FUNDS) that the API returns in its
 * RFC 7807 ProblemDetail body (decision D13). The message is safe to show to clients.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
