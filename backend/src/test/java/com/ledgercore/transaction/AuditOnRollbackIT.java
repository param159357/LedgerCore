package com.ledgercore.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

import com.ledgercore.audit.AuditAction;
import com.ledgercore.audit.AuditService;
import com.ledgercore.support.TestData.TestUser;
import com.ledgercore.support.WebIntegrationTestBase;

/**
 * Atomicity: an exception AFTER the transaction row and both journal legs are inserted (and the
 * balances already updated by the trigger) must roll ALL of it back, and the failure must still be
 * audited, as {@code TRANSACTION_FAILED}, by {@code AuditService.recordFailure} in its own transaction.
 * The failure is injected by making the {@code TRANSACTION_POSTED} audit write throw; it runs after
 * {@code LedgerPostingService.post} returns, inside the same transaction.
 */
class AuditOnRollbackIT extends WebIntegrationTestBase {

    @MockitoSpyBean
    private AuditService audit;

    private final JdbcTemplate sql = new JdbcTemplate(superuserDataSource());

    @Test
    void failureAfterTheJournalInsertRollsEverythingBackAndIsAuditedSeparately() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        data.deposit(admin, a, 5_000);

        // The injected bean is the @Transactional proxy AROUND the spy; stub the spy itself, or the
        // stubbing call would go through the proxy and hit propagation MANDATORY.
        AuditService spy = AopTestUtils.getUltimateTargetObject(audit);
        doThrow(new IllegalStateException("injected failure after the journal insert"))
                .when(spy).record(eq(alice.id()), eq(AuditAction.TRANSACTION_POSTED), any(), any(), any());

        mockMvc.perform(post("/api/v1/transfers")
                        .header(HttpHeaders.AUTHORIZATION, alice.bearer())
                        .header("Idempotency-Key", "rb-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceAccountId\":\"" + a + "\",\"destinationAccountId\":\"" + b
                                + "\",\"amountPaise\":1000}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."));

        // Nothing of the posting survived: no transaction row, no legs, balances unchanged.
        assertThat(sql.queryForObject("SELECT count(*) FROM transactions WHERE source_account_id = ? AND type = 'TRANSFER'",
                Integer.class, a)).isZero();
        assertThat(sql.queryForObject("SELECT count(*) FROM journal_entries WHERE account_id = ?", Integer.class, b))
                .isZero();
        assertThat(sql.queryForObject("SELECT balance_paise FROM accounts WHERE id = ?", Long.class, a)).isEqualTo(5_000);
        assertThat(sql.queryForObject("SELECT balance_paise FROM accounts WHERE id = ?", Long.class, b)).isZero();

        // ... but the failure is on record, written after the rollback.
        Map<String, Object> failed = sql.queryForMap("""
                SELECT actor_user_id, entity_type, details->>'operation' AS operation,
                       details->>'exception' AS exception, details::text AS raw
                FROM audit_logs WHERE action = 'TRANSACTION_FAILED' AND entity_id = ?""", a);
        assertThat(failed).containsEntry("actor_user_id", alice.id())
                .containsEntry("entity_type", "ACCOUNT")
                .containsEntry("operation", "TRANSFER")
                .containsEntry("exception", IllegalStateException.class.getName());
        // No message or stack trace is stored.
        assertThat((String) failed.get("raw")).doesNotContain("injected");
    }
}
