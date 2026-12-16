package com.ledgercore.ledger;

import static com.ledgercore.support.LedgerSql.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ledgercore.support.IntegrationTestBase;
import com.ledgercore.support.LedgerSql;

/**
 * Scenario E: financial history can't be edited or deleted. Two layers, both proven:
 * <ul>
 *   <li>the app role has no UPDATE/DELETE/TRUNCATE privilege at all → {@code 42501};</li>
 *   <li>even the OWNER, which has every privilege, is stopped by the append-only triggers → {@code LC003}.</li>
 * </ul>
 */
class AppendOnlyIT extends IntegrationTestBase {

    private static final String APPEND_ONLY = "LC003";
    private static final String PERMISSION_DENIED = "42501";

    private final LedgerSql db = new LedgerSql(appDataSource(), ownerDataSource(), superuserDataSource());

    @ParameterizedTest
    @ValueSource(strings = {"journal_entries", "transactions", "audit_logs"})
    void appRoleHasNoPrivilegeToModifyHistory(String table) {
        UUID row = existingRow(table);
        assertSqlState(() -> db.app.update("UPDATE " + table + " SET created_at = now() WHERE id = ?", row),
                PERMISSION_DENIED);
        assertSqlState(() -> db.app.update("DELETE FROM " + table + " WHERE id = ?", row), PERMISSION_DENIED);
        assertSqlState(() -> db.app.execute("TRUNCATE " + table + " CASCADE"), PERMISSION_DENIED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"journal_entries", "transactions", "audit_logs"})
    void evenTheOwnerIsStoppedByTheAppendOnlyTriggers(String table) {
        UUID row = existingRow(table);
        assertSqlState(() -> db.owner.update("UPDATE " + table + " SET created_at = now() WHERE id = ?", row),
                APPEND_ONLY);
        assertSqlState(() -> db.owner.update("DELETE FROM " + table + " WHERE id = ?", row), APPEND_ONLY);
        // Plain TRUNCATE: the BEFORE TRUNCATE statement trigger fires before anything is removed.
        // (journal_entries and audit_logs aren't referenced by FKs; transactions is, so TRUNCATE alone
        // would first fail the FK check. The trigger is what we're proving, hence the per-table SQL.)
        String truncate = table.equals("transactions")
                ? "TRUNCATE transactions, journal_entries"
                : "TRUNCATE " + table;
        assertSqlState(() -> db.owner.execute(truncate), APPEND_ONLY);
        assertThat(db.superuser.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, row))
                .isEqualTo(1);
    }

    private UUID existingRow(String table) {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        UUID txn = db.post("DEPOSIT", db.sysFunding(), account, 100, admin);
        return switch (table) {
            case "transactions" -> txn;
            case "journal_entries" -> db.superuser.queryForObject(
                    "SELECT id FROM journal_entries WHERE transaction_id = ? AND direction = 'CREDIT'", UUID.class, txn);
            case "audit_logs" -> {
                UUID id = UUID.randomUUID();
                db.app.update("INSERT INTO audit_logs (id, actor_user_id, action, entity_type, entity_id) "
                        + "VALUES (?, ?, 'TRANSACTION_POSTED', 'TRANSACTION', ?)", id, admin, txn);
                yield id;
            }
            default -> throw new IllegalArgumentException(table);
        };
    }
}
