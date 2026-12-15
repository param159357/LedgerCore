package com.ledgercore.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ledgercore.common.sql.SqlErrors;
import com.ledgercore.support.IntegrationTestBase;

/**
 * Attacks the users/accounts tables with raw SQL as {@code ledgercore_app}: proves that the app's
 * own database privileges (C6.6) and the integrity trigger (C6.3a) hold even if application code
 * were bypassed, e.g. by a bug or SQL injection.
 */
class AccountDatabaseRulesIT extends IntegrationTestBase {

    private static final String PERMISSION_DENIED = "42501";
    private static final String INTEGRITY_VIOLATION = "LC008";

    private final JdbcTemplate app = new JdbcTemplate(appDataSource());
    private final JdbcTemplate owner = new JdbcTemplate(ownerDataSource());

    @Test
    void systemAccountsAreSeeded() {
        var rows = new JdbcTemplate(superuserDataSource()).queryForList(
                "SELECT system_code, type, allow_negative, owner_user_id, balance_paise FROM accounts "
                        + "WHERE type = 'SYSTEM' ORDER BY system_code");
        assertThat(rows).extracting(r -> r.get("system_code")).containsExactly("SYS_FUNDING", "SYS_PAYOUT");
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.get("allow_negative")).isEqualTo(true);
            assertThat(r.get("owner_user_id")).isNull();
        });
    }

    @Test
    void appRoleCannotUpdateBalance() {
        UUID account = insertAccountAsApp(insertUserAsApp());
        assertSqlState(() -> app.update("UPDATE accounts SET balance_paise = 999 WHERE id = ?", account),
                PERMISSION_DENIED);
    }

    @Test
    void appRoleCannotDeleteOrTruncate() {
        UUID account = insertAccountAsApp(insertUserAsApp());
        assertSqlState(() -> app.update("DELETE FROM accounts WHERE id = ?", account), PERMISSION_DENIED);
        assertSqlState(() -> app.execute("TRUNCATE accounts"), PERMISSION_DENIED);
        assertSqlState(() -> app.update("DELETE FROM users"), PERMISSION_DENIED);
    }

    @Test
    void appRoleCannotCreateAnAdmin() {
        assertSqlState(() -> app.update(
                "INSERT INTO users (id, email, password_hash, full_name, role) VALUES (?, ?, 'x', 'Evil', 'ADMIN')",
                UUID.randomUUID(), uniqueEmail()), PERMISSION_DENIED);
        assertSqlState(() -> app.update(
                "INSERT INTO users (id, email, password_hash, full_name, enabled) VALUES (?, ?, 'x', 'Evil', true)",
                UUID.randomUUID(), uniqueEmail()), PERMISSION_DENIED);
        UUID user = insertUserAsApp();
        assertSqlState(() -> app.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", user), PERMISSION_DENIED);
    }

    @Test
    void appRoleCannotChooseProtectedAccountColumns() {
        UUID user = insertUserAsApp();
        for (String column : new String[] {"type", "system_code", "allow_negative", "status", "balance_paise"}) {
            String value = switch (column) {
                case "type" -> "'SYSTEM'";
                case "system_code" -> "'SYS_EVIL'";
                case "allow_negative" -> "true";
                case "status" -> "'ACTIVE'";
                default -> "500";
            };
            assertSqlState(() -> app.update("INSERT INTO accounts (account_number, owner_user_id, currency, "
                    + column + ") VALUES (?, ?, 'INR', " + value + ")", number(), user), PERMISSION_DENIED);
        }
    }

    @Test
    void insertWithGrantedColumnsOnlyCreatesAnActiveEmptyCustomerAccount() {
        UUID account = insertAccountAsApp(insertUserAsApp());
        Map<String, Object> row = app.queryForMap(
                "SELECT type, system_code, status, balance_paise, allow_negative FROM accounts WHERE id = ?", account);
        assertThat(row).containsEntry("type", "CUSTOMER").containsEntry("system_code", null)
                .containsEntry("status", "ACTIVE").containsEntry("balance_paise", 0L)
                .containsEntry("allow_negative", false);
    }

    @Test
    void customerAccountOwnerMustBeAnEnabledUser() {
        // An ADMIN (inserted by the owner, like the bootstrap does)
        UUID admin = UUID.randomUUID();
        owner.update("INSERT INTO users (id, email, password_hash, full_name, role) VALUES (?, ?, 'x', 'A', 'ADMIN')",
                admin, uniqueEmail());
        assertSqlState(() -> insertAccountAsApp(admin), INTEGRITY_VIOLATION);

        UUID disabled = insertUserAsApp();
        app.update("UPDATE users SET enabled = false WHERE id = ?", disabled);
        assertSqlState(() -> insertAccountAsApp(disabled), INTEGRITY_VIOLATION);

        assertSqlState(() -> insertAccountAsApp(UUID.randomUUID()), INTEGRITY_VIOLATION);
    }

    @Test
    void appRoleCannotChangeSystemAccountStatus() {
        assertSqlState(() -> app.update("UPDATE accounts SET status = 'FROZEN' WHERE system_code = 'SYS_FUNDING'"),
                INTEGRITY_VIOLATION);
    }

    @Test
    void currencyOtherThanInrIsRejected() {
        UUID user = insertUserAsApp();
        assertSqlState(() -> app.update("INSERT INTO accounts (id, account_number, owner_user_id, currency) "
                + "VALUES (?, ?, ?, 'USD')", UUID.randomUUID(), number(), user), "23514");
    }

    @Test
    void emailUniquenessIsCaseInsensitiveInTheDatabase() {
        String email = uniqueEmail();
        app.update("INSERT INTO users (id, email, password_hash, full_name) VALUES (?, ?, 'x', 'A')",
                UUID.randomUUID(), email);
        assertSqlState(() -> app.update("INSERT INTO users (id, email, password_hash, full_name) VALUES (?, ?, 'x', 'B')",
                UUID.randomUUID(), email.toUpperCase()), SqlErrors.UNIQUE_VIOLATION);
    }

    private UUID insertUserAsApp() {
        UUID id = UUID.randomUUID();
        app.update("INSERT INTO users (id, email, password_hash, full_name) VALUES (?, ?, 'x', 'DB Test')",
                id, uniqueEmail());
        return id;
    }

    private UUID insertAccountAsApp(UUID ownerId) {
        UUID id = UUID.randomUUID();
        app.update("INSERT INTO accounts (id, account_number, owner_user_id, currency) VALUES (?, ?, ?, 'INR')",
                id, number(), ownerId);
        return id;
    }

    private static String uniqueEmail() {
        return "db-" + UUID.randomUUID() + "@example.com";
    }

    private static String number() {
        return "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
    }

    private static void assertSqlState(Runnable statement, String expected) {
        assertThatThrownBy(statement::run)
                .satisfies(e -> assertThat(SqlErrors.sqlState(e)).isEqualTo(expected));
    }
}
