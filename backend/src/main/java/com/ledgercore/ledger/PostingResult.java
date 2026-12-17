package com.ledgercore.ledger;

import java.net.URI;

import org.springframework.http.ResponseEntity;

import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.ledger.dto.TransactionResponse;

/**
 * What a money-moving request produced once its transaction has COMMITTED. A rejection found after
 * locking is a result (already stored with its audit row), not an exception (C9).
 */
public sealed interface PostingResult {

    record Posted(TransactionResponse transaction) implements PostingResult {
    }

    record Rejected(String code, String message) implements PostingResult {
    }

    /**
     * 201 with a Location header, or a 422. The rejection is thrown here only to reuse the
     * ProblemDetail format: its transaction (and audit row) has already committed.
     */
    default ResponseEntity<TransactionResponse> toResponse() {
        return switch (this) {
            case Posted posted -> ResponseEntity
                    .created(URI.create("/api/v1/transactions/" + posted.transaction().id()))
                    .body(posted.transaction());
            case Rejected rejected -> throw new BusinessRuleException(rejected.code(), rejected.message());
        };
    }
}
