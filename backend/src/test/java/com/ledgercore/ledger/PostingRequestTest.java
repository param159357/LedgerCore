package com.ledgercore.ledger;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/** A malformed posting can't even be constructed: legs are derived, and the shape is checked up front. */
class PostingRequestTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();

    @Test
    void validRequestsAreAccepted() {
        assertThatCode(() -> new PostingRequest(TransactionType.TRANSFER, a, b, 1, user, "k", null, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> new PostingRequest(TransactionType.REVERSAL, a, b, 1, user, "k", "x", UUID.randomUUID()))
                .doesNotThrowAnyException();
    }

    @Test
    void invalidRequestsAreRefused() {
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, b, 0, user, "k", null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, b, -1, user, "k", null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, a, 1, user, "k", null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, b, 1, user, " ", null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, b, 1, user, "k".repeat(101), null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.TRANSFER, a, b, 1, user, "k", "d".repeat(256), null));
        // reversesTransactionId: required for REVERSAL, forbidden otherwise
        assertInvalid(() -> new PostingRequest(TransactionType.REVERSAL, a, b, 1, user, "k", null, null));
        assertInvalid(() -> new PostingRequest(TransactionType.DEPOSIT, a, b, 1, user, "k", null, UUID.randomUUID()));
        assertThatThrownBy(() -> new PostingRequest(null, a, b, 1, user, "k", null, null))
                .isInstanceOf(NullPointerException.class);
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class);
    }
}
