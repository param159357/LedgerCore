package com.ledgercore.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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

/** {@code POST /transfers}, {@code POST /withdrawals} and the history endpoints, end-to-end. */
class TransferIT extends WebIntegrationTestBase {

    private final JdbcTemplate sql = new JdbcTemplate(superuserDataSource());

    // ---- transfers ----------------------------------------------------------------------------------

    @Test
    void happyPathTransferMovesMoneyWithTwoLegsAndAnAuditRow() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        TestUser bob = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(bob);
        data.deposit(admin, a, 10_000);

        String body = transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 2_500))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern("/api/v1/transactions/.+")))
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.amountPaise").value(2_500))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$.entries[0].accountId").value(a.toString()))
                .andExpect(jsonPath("$.entries[1].direction").value("CREDIT"))
                .andExpect(jsonPath("$.entries[1].accountId").value(b.toString()))
                .andReturn().getResponse().getContentAsString();
        UUID txn = UUID.fromString(JsonPath.read(body, "$.id"));

        assertThat(balance(a)).isEqualTo(7_500);
        assertThat(balance(b)).isEqualTo(2_500);
        assertThat(sql.queryForObject("SELECT actor_user_id FROM audit_logs WHERE action = 'TRANSACTION_POSTED' "
                + "AND entity_id = ?", UUID.class, txn)).isEqualTo(alice.id());
        // The receiver is a party too, so bob can read it.
        mockMvc.perform(get("/api/v1/transactions/{id}", txn).header(HttpHeaders.AUTHORIZATION, bob.bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void destinationCanBeGivenByAccountNumber() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        data.deposit(admin, a, 1_000);
        String number = sql.queryForObject("SELECT account_number FROM accounts WHERE id = ?", String.class, b);

        transfer(alice, json(a, "\"destinationAccountNumber\":\"" + number + "\"", 400))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.destinationAccountId").value(b.toString()));
        assertThat(balance(b)).isEqualTo(400);
    }

    @Test
    void insufficientFundsIs422WithNoPostingAndARejectionAuditRow() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        data.deposit(admin, a, 1_000);

        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 1_001))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.INSUFFICIENT_FUNDS));

        assertThat(balance(a)).isEqualTo(1_000);
        assertThat(balance(b)).isZero();
        assertThat(transactionsTouching(b)).isZero();
        assertThat(rejectionCodes(a)).containsExactly(LedgerErrorCodes.INSUFFICIENT_FUNDS);
    }

    @Test
    void transferFromSomeoneElsesAccountIs404AndNotAudited() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        TestUser mallory = data.createUser();
        UUID a = data.createAccount(alice);
        UUID m = data.createAccount(mallory);
        data.deposit(admin, a, 1_000);

        transfer(mallory, json(a, "\"destinationAccountId\":\"" + m + "\"", 500))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Account not found."));
        assertThat(balance(a)).isEqualTo(1_000);
        assertThat(sql.queryForObject("SELECT count(*) FROM audit_logs WHERE actor_user_id = ?", Integer.class,
                mallory.id())).isZero();
    }

    @Test
    void preLockRejectionsAreThrownThenAudited() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        data.deposit(admin, a, 1_000);

        transfer(alice, json(a, "\"destinationAccountId\":\"" + a + "\"", 100))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.SAME_ACCOUNT));
        transfer(alice, json(a, "\"destinationAccountNumber\":\"SYS-PAYOUT\"", 100))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT));
        transfer(alice, json(a, "\"destinationAccountId\":\"" + data.createAccount(data.createUser()) + "\"",
                100_000_001L))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.AMOUNT_OVER_LIMIT));

        assertThat(balance(a)).isEqualTo(1_000);
        // Each was rolled back, then recorded by AuditService.recordRejection in its own transaction.
        assertThat(rejectionCodes(a)).containsExactlyInAnyOrder(LedgerErrorCodes.SAME_ACCOUNT,
                LedgerErrorCodes.NOT_A_CUSTOMER_ACCOUNT, LedgerErrorCodes.AMOUNT_OVER_LIMIT);
    }

    @Test
    void transferToAFrozenAccountIsRejectedAfterLocking() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        data.deposit(admin, a, 1_000);
        mockMvc.perform(patch("/api/v1/admin/accounts/{id}/status", b).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"FROZEN\"}"))
                .andExpect(status().isOk());

        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 100))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE));
        assertThat(balance(a)).isEqualTo(1_000);
        assertThat(rejectionCodes(a)).containsExactly(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE);
    }

    @Test
    void unknownDestinationIs404() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        data.deposit(admin, a, 1_000);
        transfer(alice, json(a, "\"destinationAccountId\":\"" + UUID.randomUUID() + "\"", 100))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Destination account not found."));
        transfer(alice, json(a, "\"destinationAccountNumber\":\"LC0000000000\"", 100))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidTransferRequestsAre400() throws Exception {
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        // Both destination fields, then neither.
        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\",\"destinationAccountNumber\":\"LC1\"", 100))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        transfer(alice, "{\"sourceAccountId\":\"" + a + "\",\"amountPaise\":100}").andExpect(status().isBadRequest());
        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 0)).andExpect(status().isBadRequest());
        // Missing Idempotency-Key
        mockMvc.perform(post("/api/v1/transfers").header(HttpHeaders.AUTHORIZATION, alice.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(a, "\"destinationAccountId\":\"" + b + "\"", 1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminsCannotTransferOrWithdraw() throws Exception {
        TestUser admin = data.createAdmin();
        UUID a = data.createAccount(data.createUser());
        transfer(admin, json(a, "\"destinationAccountId\":\"" + UUID.randomUUID() + "\"", 1))
                .andExpect(status().isForbidden());
        withdraw(admin, a, 1).andExpect(status().isForbidden());
    }

    // ---- withdrawals --------------------------------------------------------------------------------

    @Test
    void withdrawalDebitsMyAccountAndCreditsSysPayout() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        data.deposit(admin, a, 5_000);
        UUID payout = sql.queryForObject("SELECT id FROM accounts WHERE system_code = 'SYS_PAYOUT'", UUID.class);

        withdraw(alice, a, 1_500)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.destinationAccountId").value(payout.toString()));
        assertThat(balance(a)).isEqualTo(3_500);

        withdraw(alice, a, 3_501)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(LedgerErrorCodes.INSUFFICIENT_FUNDS));
        withdraw(data.createUser(), a, 1).andExpect(status().isNotFound());
        assertThat(balance(a)).isEqualTo(3_500);
    }

    // ---- history ------------------------------------------------------------------------------------

    @Test
    void accountHistoryShowsMyDirectionNewestFirstAndIsPrivate() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        TestUser bob = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(bob);
        data.deposit(admin, a, 10_000);
        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 2_000)).andExpect(status().isCreated());
        withdraw(alice, a, 1_000).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/accounts/{id}/transactions", a).header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.content[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$.content[1].type").value("TRANSFER"))
                .andExpect(jsonPath("$.content[1].direction").value("DEBIT"))
                .andExpect(jsonPath("$.content[1].counterpartyAccountId").value(b.toString()))
                .andExpect(jsonPath("$.content[2].type").value("DEPOSIT"))
                .andExpect(jsonPath("$.content[2].direction").value("CREDIT"));
        // Bob sees the same transfer as money in.
        mockMvc.perform(get("/api/v1/accounts/{id}/transactions", b).header(HttpHeaders.AUTHORIZATION, bob.bearer()))
                .andExpect(jsonPath("$.content[0].direction").value("CREDIT"))
                .andExpect(jsonPath("$.content[0].counterpartyAccountId").value(a.toString()));
        // Paging
        mockMvc.perform(get("/api/v1/accounts/{id}/transactions?page=1&size=2", a)
                        .header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].type").value("DEPOSIT"));
        // Someone else's account → 404 (D11)
        mockMvc.perform(get("/api/v1/accounts/{id}/transactions", a).header(HttpHeaders.AUTHORIZATION, bob.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminSearchFiltersByAccountTypeAndTime() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser alice = data.createUser();
        UUID a = data.createAccount(alice);
        UUID b = data.createAccount(data.createUser());
        data.deposit(admin, a, 10_000);
        transfer(alice, json(a, "\"destinationAccountId\":\"" + b + "\"", 100)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/admin/transactions?accountId={a}", a).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("TRANSFER"))
                .andExpect(jsonPath("$.content[0].initiatedByUserId").value(alice.id().toString()));
        mockMvc.perform(get("/api/v1/admin/transactions?accountId={a}&type=DEPOSIT", a)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("DEPOSIT"));
        mockMvc.perform(get("/api/v1/admin/transactions?accountId={a}&from=2999-01-01T00:00:00Z", a)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/admin/transactions?accountId={a}&to=2999-01-01T00:00:00Z", a)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/v1/admin/transactions").header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andExpect(status().isForbidden());
    }

    // ---- helpers -----------------------------------------------------------------------------------

    private ResultActions transfer(TestUser caller, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/transfers")
                .header(HttpHeaders.AUTHORIZATION, caller.bearer())
                .header("Idempotency-Key", "t-" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions withdraw(TestUser caller, UUID account, long amount) throws Exception {
        return mockMvc.perform(post("/api/v1/withdrawals")
                .header(HttpHeaders.AUTHORIZATION, caller.bearer())
                .header("Idempotency-Key", "w-" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + account + "\",\"amountPaise\":" + amount + "}"));
    }

    private static String json(UUID source, String destination, long amount) {
        return "{\"sourceAccountId\":\"" + source + "\"," + destination + ",\"amountPaise\":" + amount
                + ",\"description\":\"test\"}";
    }

    private long balance(UUID account) {
        return sql.queryForObject("SELECT balance_paise FROM accounts WHERE id = ?", Long.class, account);
    }

    private int transactionsTouching(UUID account) {
        return sql.queryForObject(
                "SELECT count(*) FROM transactions WHERE source_account_id = ? OR destination_account_id = ?",
                Integer.class, account, account);
    }

    private List<String> rejectionCodes(UUID account) {
        return sql.queryForList("SELECT details->>'code' FROM audit_logs WHERE action = 'TRANSACTION_REJECTED' "
                + "AND entity_id = ?", String.class, account);
    }
}
