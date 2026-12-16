package com.ledgercore.account;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.support.TestData.TestUser;
import com.ledgercore.support.WebIntegrationTestBase;

/** Module 2 end-to-end, plus Scenario G (RBAC and ownership) from the master plan. */
class AccountIT extends WebIntegrationTestBase {

    @Test
    void createdAccountIsInrActiveWithZeroBalance() throws Exception {
        TestUser user = data.createUser();
        mockMvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountNumber", matchesPattern("LC\\d{10}")))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.balancePaise").value(0));
    }

    @Test
    void createdAccountRowMatchesTheDatabaseDefaults() throws Exception {
        TestUser user = data.createUser();
        UUID id = data.createAccount(user);
        var row = new JdbcTemplate(superuserDataSource()).queryForMap(
                "SELECT owner_user_id, type, system_code, status, balance_paise, allow_negative, currency "
                        + "FROM accounts WHERE id = ?", id);
        org.assertj.core.api.Assertions.assertThat(row)
                .containsEntry("owner_user_id", user.id())
                .containsEntry("type", "CUSTOMER")
                .containsEntry("system_code", null)
                .containsEntry("status", "ACTIVE")
                .containsEntry("balance_paise", 0L)
                .containsEntry("allow_negative", false)
                .containsEntry("currency", "INR");
    }

    @Test
    void listReturnsOnlyMyAccounts() throws Exception {
        TestUser alice = data.createUser();
        TestUser bob = data.createUser();
        UUID a1 = data.createAccount(alice);
        UUID a2 = data.createAccount(alice);
        data.createAccount(bob);

        mockMvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id", hasItems(a1.toString(), a2.toString())));
    }

    @Test
    void ownerCanReadAccountAndBalance() throws Exception {
        TestUser user = data.createUser();
        UUID id = data.createAccount(user);
        mockMvc.perform(get("/api/v1/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
        mockMvc.perform(get("/api/v1/accounts/{id}/balance", id).header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise").value(0))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.balanceFormatted").exists());
    }

    /** Scenario G, part 2: another user's account looks exactly like a missing one (IDOR, D11). */
    @Test
    void otherUsersAccountAndBalanceReturn404LikeAMissingAccount() throws Exception {
        TestUser alice = data.createUser();
        TestUser bob = data.createUser();
        UUID bobsAccount = data.createAccount(bob);

        for (String path : new String[] {"/api/v1/accounts/{id}", "/api/v1/accounts/{id}/balance"}) {
            expectNotFound(mockMvc.perform(get(path, bobsAccount).header(HttpHeaders.AUTHORIZATION, alice.bearer())));
            expectNotFound(mockMvc.perform(get(path, UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, alice.bearer())));
        }
    }

    @Test
    void systemAccountsAreInvisibleToUsers() throws Exception {
        TestUser user = data.createUser();
        UUID funding = new JdbcTemplate(superuserDataSource())
                .queryForObject("SELECT id FROM accounts WHERE system_code = 'SYS_FUNDING'", UUID.class);
        expectNotFound(mockMvc.perform(get("/api/v1/accounts/{id}", funding)
                .header(HttpHeaders.AUTHORIZATION, user.bearer())));
    }

    @Test
    void malformedIdOrPagingReturns400() throws Exception {
        TestUser user = data.createUser();
        mockMvc.perform(get("/api/v1/accounts/not-a-uuid").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/accounts?size=101").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/accounts?page=-1").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void accountEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/accounts")).andExpect(status().isUnauthorized());
    }

    /** Scenario G, part 1. */
    @Test
    void userCallingAdminEndpointsGets403() throws Exception {
        TestUser user = data.createUser();
        UUID own = data.createAccount(user);
        mockMvc.perform(get("/api/v1/admin/accounts").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        changeStatus(user, own, "FROZEN").andExpect(status().isForbidden());
    }

    @Test
    void adminCannotUseCustomerAccountEndpoints() throws Exception {
        TestUser admin = data.createAdmin();
        mockMvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminListsAndFiltersAccounts() throws Exception {
        TestUser admin = data.createAdmin();
        mockMvc.perform(get("/api/v1/admin/accounts?type=SYSTEM&size=100")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].systemCode", hasItems("SYS_FUNDING", "SYS_PAYOUT")))
                .andExpect(jsonPath("$.content[*].allowNegative", everyItem(is(true))));

        TestUser user = data.createUser();
        UUID id = data.createAccount(user);
        changeStatus(admin, id, "FROZEN").andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/accounts?status=FROZEN&type=CUSTOMER&size=100")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItems(id.toString())))
                .andExpect(jsonPath("$.content[*].status", everyItem(is("FROZEN"))));
    }

    @Test
    void adminFreezesAndReactivatesAnAccount() throws Exception {
        TestUser admin = data.createAdmin();
        TestUser user = data.createUser();
        UUID id = data.createAccount(user);

        changeStatus(admin, id, "FROZEN")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"))
                .andExpect(jsonPath("$.version").value(1));
        // The owner sees the new status.
        mockMvc.perform(get("/api/v1/accounts/{id}", id).header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(jsonPath("$.status").value("FROZEN"));
        changeStatus(admin, id, "ACTIVE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(2));
        // Same status again: no-op, version unchanged.
        changeStatus(admin, id, "ACTIVE").andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void statusChangeIsAuditedInTheSameTransaction() throws Exception {
        TestUser admin = data.createAdmin();
        UUID id = data.createAccount(data.createUser());
        changeStatus(admin, id, "FROZEN").andExpect(status().isOk());
        changeStatus(admin, id, "FROZEN").andExpect(status().isOk()); // no-op: not audited

        var rows = new JdbcTemplate(superuserDataSource()).queryForList(
                "SELECT actor_user_id, entity_type, details->>'from' AS from_status, details->>'to' AS to_status "
                        + "FROM audit_logs WHERE action = 'ACCOUNT_STATUS_CHANGED' AND entity_id = ?", id);
        org.assertj.core.api.Assertions.assertThat(rows).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(rows.get(0))
                .containsEntry("actor_user_id", admin.id())
                .containsEntry("entity_type", "ACCOUNT")
                .containsEntry("from_status", "ACTIVE")
                .containsEntry("to_status", "FROZEN");
    }

    @Test
    void closedIsFinal() throws Exception {
        TestUser admin = data.createAdmin();
        UUID id = data.createAccount(data.createUser());
        changeStatus(admin, id, "CLOSED").andExpect(status().isOk());
        changeStatus(admin, id, "ACTIVE")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(AccountService.ACCOUNT_CLOSED));
    }

    @Test
    void systemAccountStatusCannotBeChanged() throws Exception {
        TestUser admin = data.createAdmin();
        UUID funding = new JdbcTemplate(superuserDataSource())
                .queryForObject("SELECT id FROM accounts WHERE system_code = 'SYS_FUNDING'", UUID.class);
        changeStatus(admin, funding, "FROZEN")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(AccountService.SYSTEM_ACCOUNT_IMMUTABLE));
        String status = new JdbcTemplate(superuserDataSource())
                .queryForObject("SELECT status FROM accounts WHERE id = ?", String.class, funding);
        org.assertj.core.api.Assertions.assertThat(status).isEqualTo("ACTIVE");
    }

    @Test
    void invalidStatusChangeRequestsAreRejected() throws Exception {
        TestUser admin = data.createAdmin();
        UUID id = data.createAccount(data.createUser());
        mockMvc.perform(patch("/api/v1/admin/accounts/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELETED\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/admin/accounts/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        expectNotFound(changeStatus(admin, UUID.randomUUID(), "FROZEN"));
    }

    private ResultActions changeStatus(TestUser caller, UUID accountId, String status) throws Exception {
        return mockMvc.perform(patch("/api/v1/admin/accounts/{id}/status", accountId)
                .header(HttpHeaders.AUTHORIZATION, caller.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\"}"));
    }

    private static void expectNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ResourceNotFoundException.CODE))
                .andExpect(jsonPath("$.detail").value("Account not found."));
    }
}
