package com.ledgercore.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Resource not found → 404. Also used when a resource exists but belongs to someone else
 * (decision D11), so the API never reveals which IDs exist.
 */
public class ResourceNotFoundException extends ApiException {

    public static final String CODE = "RESOURCE_NOT_FOUND";

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, CODE, message);
    }
}
