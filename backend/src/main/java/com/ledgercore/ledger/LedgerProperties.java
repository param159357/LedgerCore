package com.ledgercore.ledger;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import com.ledgercore.common.exception.BusinessRuleException;

import jakarta.validation.constraints.Positive;

/**
 * Ledger limits (D15). {@code maxTransactionPaise} defaults to ₹10,00,000 (100,000,000 paise),
 * which also keeps all {@code long} arithmetic far from overflow.
 */
@Validated
@ConfigurationProperties("ledgercore.ledger")
public record LedgerProperties(@Positive long maxTransactionPaise) {

    /** Business validation (C9 step 1): thrown before anything is written. */
    public void requireWithinLimit(long amountPaise) {
        if (amountPaise > maxTransactionPaise) {
            throw new BusinessRuleException(LedgerErrorCodes.AMOUNT_OVER_LIMIT,
                    "The amount exceeds the per-transaction maximum of " + maxTransactionPaise + " paise.");
        }
    }
}
