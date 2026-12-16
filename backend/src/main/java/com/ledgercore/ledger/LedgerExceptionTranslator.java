package com.ledgercore.ledger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.ledgercore.common.exception.ApiException;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ConflictException;
import com.ledgercore.common.sql.SqlErrors;

/**
 * Turns database rule violations into domain exceptions (C6 table). Called by money-moving services
 * AFTER their transaction has ended, on whatever was thrown (statement errors and COMMIT-time errors
 * from the deferred triggers alike).
 * <ul>
 *   <li>LC004 → 422 {@code LEDGER_RULE_VIOLATION}, logged at ERROR: services check these rules first,
 *       so reaching the database rule means an application check is missing.</li>
 *   <li>LC009 → 422 {@code ACCOUNT_NOT_ACTIVE}; {@code 23514} on the balance CHECK → 422
 *       {@code INSUFFICIENT_FUNDS} (backstops; the service normally returns these itself).</li>
 *   <li>{@code 23505} on {@code reverses_transaction_id} → 409 {@code ALREADY_REVERSED}; on
 *       {@code (initiated_by_user_id, idempotency_key)} → 409 {@code DUPLICATE_POSTING}.</li>
 *   <li>LC001–LC003, LC005–LC008 → {@link LedgerIntegrityException} (500): a bug, never the client's fault.</li>
 * </ul>
 * Anything else is returned unchanged.
 */
@Component
public class LedgerExceptionTranslator {

    private static final Logger log = LoggerFactory.getLogger(LedgerExceptionTranslator.class);

    static final String BALANCE_CHECK_CONSTRAINT = "accounts_non_negative_ck";
    static final String REVERSAL_UNIQUE_CONSTRAINT = "transactions_reverses_transaction_id_key";
    static final String IDEMPOTENCY_UNIQUE_CONSTRAINT = "transactions_idempotency_key_uq";

    public RuntimeException translate(RuntimeException e) {
        if (e instanceof ApiException) {
            return e;
        }
        String state = SqlErrors.sqlState(e);
        if (state == null) {
            return e;
        }
        return switch (state) {
            case "LC004" -> {
                log.error("Ledger rule LC004 reached the database: an application check is missing", e);
                yield new BusinessRuleException(LedgerErrorCodes.LEDGER_RULE_VIOLATION,
                        "The transaction breaks a ledger rule.");
            }
            case "LC009" -> new BusinessRuleException(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE, "Both accounts must be ACTIVE.");
            case "LC001", "LC002", "LC003", "LC005", "LC006", "LC007", "LC008" -> new LedgerIntegrityException(state, e);
            case "23514" -> SqlErrors.mentions(e, BALANCE_CHECK_CONSTRAINT)
                    ? new BusinessRuleException(LedgerErrorCodes.INSUFFICIENT_FUNDS, "Insufficient funds.")
                    : e;
            case SqlErrors.UNIQUE_VIOLATION -> {
                if (SqlErrors.mentions(e, REVERSAL_UNIQUE_CONSTRAINT)) {
                    yield new ConflictException(LedgerErrorCodes.ALREADY_REVERSED, "The transaction is already reversed.");
                }
                if (SqlErrors.mentions(e, IDEMPOTENCY_UNIQUE_CONSTRAINT)) {
                    yield new ConflictException(LedgerErrorCodes.DUPLICATE_POSTING,
                            "A transaction with this Idempotency-Key already exists.");
                }
                yield e;
            }
            default -> e;
        };
    }
}
