package com.ledgercore.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.UncategorizedSQLException;

import com.ledgercore.common.exception.ApiException;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ConflictException;
import com.ledgercore.common.exception.ResourceNotFoundException;

class LedgerExceptionTranslatorTest {

    private final LedgerExceptionTranslator translator = new LedgerExceptionTranslator();

    @Test
    void lc004IsALedgerRuleViolation422() {
        assertCode(translator.translate(db("LC004", "Invalid DEPOSIT")), 422, LedgerErrorCodes.LEDGER_RULE_VIOLATION);
    }

    @Test
    void lc009IsAccountNotActive422() {
        assertCode(translator.translate(db("LC009", "Account not ACTIVE")), 422, LedgerErrorCodes.ACCOUNT_NOT_ACTIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LC001", "LC002", "LC003", "LC005", "LC006", "LC007", "LC008"})
    void integrityViolationsAreBugsNotClientErrors(String state) {
        RuntimeException t = translator.translate(db(state, "boom"));
        assertThat(t).isInstanceOf(LedgerIntegrityException.class);
        assertThat(((LedgerIntegrityException) t).getSqlState()).isEqualTo(state);
    }

    @Test
    void balanceCheckViolationIsInsufficientFunds() {
        RuntimeException e = integrity("23514",
                "new row for relation \"accounts\" violates check constraint \"accounts_non_negative_ck\"");
        assertCode(translator.translate(e), 422, LedgerErrorCodes.INSUFFICIENT_FUNDS);
        // Another CHECK stays as it is.
        RuntimeException other = integrity("23514", "violates check constraint \"transactions_amount_positive_ck\"");
        assertThat(translator.translate(other)).isSameAs(other);
    }

    @Test
    void uniqueViolationsAreMappedByConstraintName() {
        assertCode(translator.translate(integrity("23505",
                "duplicate key value violates unique constraint \"transactions_reverses_transaction_id_key\"")),
                409, LedgerErrorCodes.ALREADY_REVERSED);
        assertCode(translator.translate(integrity("23505",
                "duplicate key value violates unique constraint \"transactions_idempotency_key_uq\"")),
                409, LedgerErrorCodes.DUPLICATE_POSTING);
        RuntimeException other = integrity("23505", "violates unique constraint \"users_email_lower_uq\"");
        assertThat(translator.translate(other)).isSameAs(other);
    }

    @Test
    void apiExceptionsAndNonSqlErrorsPassThrough() {
        RuntimeException notFound = new ResourceNotFoundException("x");
        assertThat(translator.translate(notFound)).isSameAs(notFound);
        RuntimeException bug = new IllegalStateException("x");
        assertThat(translator.translate(bug)).isSameAs(bug);
    }

    private static RuntimeException db(String state, String message) {
        return new UncategorizedSQLException("post", "INSERT ...", new SQLException(message, state));
    }

    private static RuntimeException integrity(String state, String message) {
        return new DataIntegrityViolationException("insert", new SQLException(message, state));
    }

    private static void assertCode(RuntimeException e, int status, String code) {
        assertThat(e).isInstanceOfAny(BusinessRuleException.class, ConflictException.class);
        ApiException api = (ApiException) e;
        assertThat(api.getStatus().value()).isEqualTo(status);
        assertThat(api.getCode()).isEqualTo(code);
    }
}
