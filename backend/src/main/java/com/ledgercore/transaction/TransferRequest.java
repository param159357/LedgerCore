package com.ledgercore.transaction;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /transfers}. The destination is given EITHER by id OR by account number (C8), never both.
 * The per-transaction maximum is configurable, so it's checked by the service (422 AMOUNT_OVER_LIMIT).
 */
public record TransferRequest(
        @NotNull UUID sourceAccountId,
        UUID destinationAccountId,
        @Size(max = 20) @Pattern(regexp = "[A-Z0-9-]+") String destinationAccountNumber,
        @NotNull @Positive Long amountPaise,
        @Size(max = 255) String description) {

    @Schema(hidden = true)
    @AssertTrue(message = "give exactly one of destinationAccountId and destinationAccountNumber")
    public boolean isDestinationGivenOnce() {
        return (destinationAccountId == null) != (destinationAccountNumber == null);
    }
}
