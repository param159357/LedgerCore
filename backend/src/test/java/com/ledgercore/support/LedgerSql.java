package com.ledgercore.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.function.Consumer;

import javax.sql.DataSource;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.common.sql.SqlErrors;

/**
 * Raw-SQL helpers for attacking the ledger directly (no Spring services involved).
 * <ul>
 *   <li>{@link #app} runs as {@code ledgercore_app}: proves what the application's own privileges allow.</li>
 *   <li>{@link #owner} runs as {@code ledgercore_owner}: has the table privileges, so only the
 *       triggers stand in its way (used to show LC003 / LC006 where the app role gets 42501).</li>
 *   <li>{@link #superuser}: only for checks no project role can make, never to "fix" data.</li>
 * </ul>
 * Every helper creates fresh users and accounts: ledger tables are append-only, so tests never clean up.
 */
public final class LedgerSql {

    public final JdbcTemplate app;
    public final JdbcTemplate owner;
    public final JdbcTemplate superuser;
    private final TransactionTemplate appTx;

    public LedgerSql(DataSource appDataSource, DataSource ownerDataSource, DataSource superuserDataSource) {
        this.app = new JdbcTemplate(appDataSource);
        this.owner = new JdbcTemplate(ownerDataSource);
        this.superuser = new JdbcTemplate(superuserDataSource);
        // Same DataSource instance as `app`, so `app` statements inside inAppTransaction share one connection.
        this.appTx = new TransactionTemplate(new DataSourceTransactionManager(appDataSource));
    }

    // ---- fixtures ---------------------------------------------------------------------------------

    /** An enabled USER, inserted as the app role (like registration does). */
    public UUID user() {
        UUID id = UUID.randomUUID();
        app.update("INSERT INTO users (id, email, password_hash, full_name) VALUES (?, ?, 'x', 'Ledger Test')",
                id, "ledger-" + id + "@example.com");
        return id;
    }

    /** An ADMIN: only the owner can insert one (C6.6). */
    public UUID admin() {
        UUID id = UUID.randomUUID();
        owner.update("INSERT INTO users (id, email, password_hash, full_name, role) VALUES (?, ?, 'x', 'Admin', 'ADMIN')",
                id, "ledger-admin-" + id + "@example.com");
        return id;
    }

    /** An empty ACTIVE customer account, inserted as the app role with the granted columns only. */
    public UUID account(UUID ownerUserId) {
        UUID id = UUID.randomUUID();
        app.update("INSERT INTO accounts (id, account_number, owner_user_id, currency) VALUES (?, ?, ?, 'INR')",
                id, "T" + id.toString().replace("-", "").substring(0, 15), ownerUserId);
        return id;
    }

    public UUID sysFunding() {
        return app.queryForObject("SELECT id FROM accounts WHERE system_code = 'SYS_FUNDING'", UUID.class);
    }

    public UUID sysPayout() {
        return app.queryForObject("SELECT id FROM accounts WHERE system_code = 'SYS_PAYOUT'", UUID.class);
    }

    /** A customer account funded by a valid DEPOSIT of {@code amount}. */
    public UUID fundedAccount(UUID ownerUserId, UUID admin, long amount) {
        UUID account = account(ownerUserId);
        post("DEPOSIT", sysFunding(), account, amount, admin);
        return account;
    }

    // ---- raw postings ------------------------------------------------------------------------------

    /** Inserts only the transaction row (posting_txid is forced by the trigger). */
    public UUID insertTransaction(JdbcTemplate j, String type, UUID source, UUID destination, long amount,
                                  UUID initiator, UUID reverses) {
        UUID id = UUID.randomUUID();
        j.update("""
                INSERT INTO transactions (id, reference, type, amount_paise, currency, source_account_id,
                    destination_account_id, initiated_by_user_id, reverses_transaction_id, idempotency_key)
                VALUES (?, ?, ?, ?, 'INR', ?, ?, ?, ?, ?)""",
                id, "RAW-" + id, type, amount, source, destination, initiator, reverses, "raw-" + id);
        return id;
    }

    public UUID insertTransaction(JdbcTemplate j, String type, UUID source, UUID destination, long amount, UUID initiator) {
        return insertTransaction(j, type, source, destination, amount, initiator, null);
    }

    public void insertEntry(JdbcTemplate j, UUID transactionId, String direction, UUID account, long amount) {
        j.update("INSERT INTO journal_entries (transaction_id, account_id, direction, amount_paise) VALUES (?, ?, ?, ?)",
                transactionId, account, direction, amount);
    }

    /** A complete, valid posting (transaction + DEBIT + CREDIT) in one app-role transaction. */
    public UUID post(String type, UUID source, UUID destination, long amount, UUID initiator, UUID reverses) {
        return appTx.execute(s -> {
            UUID txn = insertTransaction(app, type, source, destination, amount, initiator, reverses);
            insertEntry(app, txn, "DEBIT", source, amount);
            insertEntry(app, txn, "CREDIT", destination, amount);
            return txn;
        });
    }

    public UUID post(String type, UUID source, UUID destination, long amount, UUID initiator) {
        return post(type, source, destination, amount, initiator, null);
    }

    /** Runs {@code work} as the app role in ONE database transaction; any error rolls it all back. */
    public void inAppTransaction(Consumer<JdbcTemplate> work) {
        appTx.executeWithoutResult(s -> work.accept(app));
    }

    // ---- reads ---------------------------------------------------------------------------------------

    public long balance(UUID account) {
        return superuser.queryForObject("SELECT balance_paise FROM accounts WHERE id = ?", Long.class, account);
    }

    /** The authoritative balance: SUM(credits) − SUM(debits) from the journal (D3). */
    public long journalBalance(UUID account) {
        return superuser.queryForObject("""
                SELECT COALESCE(SUM(CASE direction WHEN 'CREDIT' THEN amount_paise ELSE -amount_paise END), 0)
                FROM journal_entries WHERE account_id = ?""", Long.class, account);
    }

    public String status(UUID account) {
        return superuser.queryForObject("SELECT status FROM accounts WHERE id = ?", String.class, account);
    }

    /** Sum of ALL account balances. Every posting balances, so this is always exactly 0 (D3). */
    public long globalSum() {
        return superuser.queryForObject("SELECT COALESCE(SUM(balance_paise), 0) FROM accounts", Long.class);
    }

    public int transactionsTouching(UUID account) {
        return superuser.queryForObject(
                "SELECT count(*) FROM transactions WHERE source_account_id = ? OR destination_account_id = ?",
                Integer.class, account, account);
    }

    public int entriesOn(UUID account) {
        return superuser.queryForObject("SELECT count(*) FROM journal_entries WHERE account_id = ?", Integer.class, account);
    }

    public static void assertSqlState(ThrowingCallable statement, String expected) {
        assertThatThrownBy(statement)
                .satisfies(e -> assertThat(SqlErrors.sqlState(e)).as("SQLSTATE").isEqualTo(expected));
    }
}
