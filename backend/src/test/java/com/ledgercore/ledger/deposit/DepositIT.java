package com.ledgercore.ledger.deposit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.ledgercore.ledger.LedgerErrorCodes;
import com.ledgercore.support.TestData.TestUser;
import com.ledgercore.support.WebIntegrationTestBase;

/** {@code POST /api/v1/admin/deposits} and {@code GET /api/v1/transactions/{id}} end-to-end. */
class DepositIT extends WebIntegrationTestBase {

    private final JdbcTemplate sql = new JdbcTemplate(superuserDataSource());

    @Test
    void adminDepositPostsTwoLegsAndUpdatesTheBalance() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID account = data.createAccount(alice);
        UUID funding = systemAccount("SYS_FUNDING");

        String body = deposit(admin, account, 50_000, key())
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern("/api/v1/transactions/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.amountPaise").value(50_000))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.reference", matchesPattern("TXN-\\d{8}-[0-9A-Z]{10}")))
                .andExpect(jsonPath("$.sourceAccountId").value(funding.toString()))
                .andExpect(jsonPath("$.destinationAccountId").value(account.toString()))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$.entries[0].accountId").value(funding.toString()))
                .andExpect(jsonPath("$.entries[1].direction").value("CREDIT"))
                .andExpect(jsonPath("$.entries[1].accountId").value(account.toString()))
                .andReturn().getResponse().getContentAsString();
        UUID txn = UUID.fromString(JsonPath.read(body, "$.id"));

        mockMvc.perform(get("/api/v1/accounts/{id}/balance", account).header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andExpect(jsonPath("$.balancePaise").value(50_000));

        // Visible to the party and to admins, with its journal entries; 404 for anyone else (D11).
        for (TestUser reader : List.of(alice, admin)) {
            mockMvc.perform(get("/api/v1/transactions/{id}", txn).header(HttpHeaders.AUTHORIZATION, reader.bearer()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(txn.toString()))
                    .andExpect(jsonPath("$.entries.length()").value(2))
                    .andExpect(jsonPath("$.entries[1].amountPaise").value(50_000));
        }
        mockMvc.perform(get("/api/v1/transactions/{id}", txn).header(HttpHeaders.AUTHORIZATION, data.createUser().bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/transactions/{id}", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isNotFound());

        // Audited in the posting transaction.
        Map<String, Object> audit = sql.queryForMap("""
                SELECT actor_user_id, entity_type, details->>'type' AS type, details->>'amountPaise' AS amount
                FROM audit_logs WHERE action = 'TRANSACTION_POSTED' AND entity_id = ?""", txn);
        assertThat(audit).containsEntry("actor_user_id", admin.id()).containsEntry("entity_type", "TRANSACTION")
                .containsEntry("type", "DEPOSIT").containsEntry("amount", "50000");
        assertThat(sql.queryForObject("SELECT COALESCE(SUM(balance_paise), 0) FROM accounts", Long.class)).isZero();
    }

    @Test
    void sameIdempotencyKeyCannotPostTwice() throws Exception {
        TestUser admin = data.createAdmin();
        UUID account = data.createAccount(data.createUser());
        String key = key();

        deposit(admin, account, 1_000, key).andExpect(status().isCreated());
        deposit(admin, account, 1_000, key)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.DUPLICATE_POSTING));

        assertThat(sql.queryForObject("SELECT count(*) FROM transactions WHERE idempotency_key = ?", Integer.class, key))
                .isEqualTo(1);
        assertThat(balance(account)).isEqualTo(1_000);
        // The same key from a DIFFERENT admin is a different scope (initiated_by_user_id, idempotency_key).
        deposit(data.createAdmin(), account, 1_000, key).andExpect(status().isCreated());
    }

    @Test
    void depositToAFrozenAccountIsRejectedAndTheRejectionIsAudited() throws Exception {
        TestUser admin = data.createAdmin();
        UUID account = data.createAccount(data.createUser());
        mockMvc.perform(patch("/api/v1/admin/accounts/{id}/status", account)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"FROZEN\"}"))
                .andExpect(status().isOk());

        deposit(admin, account, 1_000, key())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE));

        assertThat(balance(account)).isZero();
        assertThat(rejectionCodes(account)).containsExactly(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE);
    }

    @Test
    void amountOverTheLimitIsRejectedBeforePostingAndAudited() throws Exception {
        TestUser admin = data.createAdmin();
        UUID account = data.createAccount(data.createUser());
        deposit(admin, account, 100_000_001L, key())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.AMOUNT_OVER_LIMIT));
        assertThat(balance(account)).isZero();
        // Thrown before posting → rolled back → recorded afterwards in its own transaction.
        assertThat(rejectionCodes(account)).containsExactly(LedgerErrorCodes.AMOUNT_OVER_LIMIT);
    }

    @Test
    void depositIntoASystemAccountIsRejected() throws Exception {
        TestUser admin = data.createAdmin();
        deposit(admin, systemAccount("SYS_PAYOUT"), 1_000, key())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT));
    }

    @Test
    void unknownAccountIsNotFoundAndNotAudited() throws Exception {
        TestUser admin = data.createAdmin();
        UUID unknown = UUID.randomUUID();
        deposit(admin, unknown, 1_000, key()).andExpect(status().isNotFound());
        assertThat(sql.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_id = ?", Integer.class, unknown))
                .isZero();
    }

    @Test
    void onlyAdminsCanDeposit() throws Exception {
        TestUser user = data.createUser();
        UUID account = data.createAccount(user);
        deposit(user, account, 1_000, key()).andExpect(status().isForbidden());
        assertThat(balance(account)).isZero();
    }

    @Test
    void invalidRequestsAreRejectedWith400() throws Exception {
        TestUser admin = data.createAdmin();
        UUID account = data.createAccount(data.createUser());
        // Missing / malformed Idempotency-Key
        mockMvc.perform(post("/api/v1/admin/deposits").header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body(account, 1_000)))
                .andExpect(status().isBadRequest());
        deposit(admin, account, 1_000, "not a valid key!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        deposit(admin, account, 1_000, "k".repeat(101)).andExpect(status().isBadRequest());
        // Non-positive amounts
        deposit(admin, account, 0, key()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("amountPaise"));
        deposit(admin, account, -5, key()).andExpect(status().isBadRequest());
        assertThat(balance(account)).isZero();
    }

    // ---- helpers -----------------------------------------------------------------------------------

    private ResultActions deposit(TestUser caller, UUID account, long amount, String key) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/deposits")
                .header(HttpHeaders.AUTHORIZATION, caller.bearer())
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(account, amount)));
    }

    private static String body(UUID account, long amount) {
        return """
                {"accountId":"%s","amountPaise":%d,"description":"test deposit"}""".formatted(account, amount);
    }

    private static String key() {
        return "dep-" + UUID.randomUUID();
    }

    private UUID systemAccount(String code) {
        return sql.queryForObject("SELECT id FROM accounts WHERE system_code = ?", UUID.class, code);
    }

    private long balance(UUID account) {
        return sql.queryForObject("SELECT balance_paise FROM accounts WHERE id = ?", Long.class, account);
    }

    private List<String> rejectionCodes(UUID account) {
        return sql.queryForList("SELECT details->>'code' FROM audit_logs WHERE action = 'TRANSACTION_REJECTED' "
                + "AND entity_id = ?", String.class, account);
    }
}
