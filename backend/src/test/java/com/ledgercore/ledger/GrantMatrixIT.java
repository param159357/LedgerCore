package com.ledgercore.ledger;

import static java.util.stream.Collectors.toCollection;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ledgercore.support.IntegrationTestBase;

/**
 * The app role's privileges match the C6.6 grant matrix EXACTLY: nothing missing, nothing extra.
 * Read from {@code information_schema} while connected as {@code ledgercore_app}, so the views
 * show precisely the grants that role holds.
 */
class GrantMatrixIT extends IntegrationTestBase {

    private final JdbcTemplate app = new JdbcTemplate(appDataSource());

    @Test
    void tableLevelGrantsMatchTheMatrix() {
        Map<String, Set<String>> actual = new TreeMap<>();
        app.query("""
                SELECT table_name, privilege_type FROM information_schema.role_table_grants
                WHERE grantee = current_user AND table_schema = 'public'""",
                rs -> {
                    actual.computeIfAbsent(rs.getString(1), k -> new TreeSet<>()).add(rs.getString(2));
                });

        assertThat(actual).isEqualTo(Map.of(
                "users", Set.of("SELECT"),
                "accounts", Set.of("SELECT"),
                "transactions", Set.of("SELECT", "INSERT"),
                "journal_entries", Set.of("SELECT", "INSERT"),
                "audit_logs", Set.of("SELECT", "INSERT")));
    }

    @Test
    void columnLevelInsertAndUpdateGrantsMatchTheMatrix() {
        assertThat(columns("users", "INSERT"))
                .containsExactlyInAnyOrder("id", "email", "password_hash", "full_name", "created_at");
        assertThat(columns("users", "UPDATE"))
                .containsExactlyInAnyOrder("full_name", "password_hash", "enabled");
        assertThat(columns("accounts", "INSERT"))
                .containsExactlyInAnyOrder("id", "account_number", "owner_user_id", "currency", "version",
                        "created_at", "updated_at");
        assertThat(columns("accounts", "UPDATE"))
                .containsExactlyInAnyOrder("status", "updated_at", "version");
        // Append-only tables: no column may be updated.
        assertThat(columns("transactions", "UPDATE")).isEmpty();
        assertThat(columns("journal_entries", "UPDATE")).isEmpty();
        assertThat(columns("audit_logs", "UPDATE")).isEmpty();
        // In particular, balance_paise can't be updated by the app role.
        assertThat(columns("accounts", "UPDATE")).doesNotContain("balance_paise");
    }

    @Test
    void noDangerousPrivilegesAnywhere() {
        List<String> dangerous = app.queryForList("""
                SELECT table_name || ':' || privilege_type FROM information_schema.role_table_grants
                WHERE grantee = current_user
                  AND privilege_type IN ('DELETE', 'TRUNCATE', 'TRIGGER', 'REFERENCES', 'UPDATE')""", String.class);
        assertThat(dangerous).isEmpty();
        assertThat(app.queryForObject("SELECT has_table_privilege('flyway_schema_history', 'SELECT')", Boolean.class))
                .isFalse();
        assertThat(app.queryForObject("SELECT has_schema_privilege('public', 'CREATE')", Boolean.class)).isFalse();
    }

    private Set<String> columns(String table, String privilege) {
        return app.queryForList("""
                SELECT column_name FROM information_schema.column_privileges
                WHERE grantee = current_user AND table_schema = 'public' AND table_name = ? AND privilege_type = ?""",
                String.class, table, privilege).stream().collect(toCollection(TreeSet::new));
    }
}
