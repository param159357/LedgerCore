package com.ledgercore.ledger;

import static com.ledgercore.support.LedgerSql.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ledgercore.common.sql.SqlErrors;
import com.ledgercore.support.IntegrationTestBase;
import com.ledgercore.support.LedgerSql;

/**
 * Account status enforced by PostgreSQL (C6.1, {@code LC009}), as {@code ledgercore_app} with raw SQL.
 * The application checks status itself after locking; this is the backstop for any code path that
 * bypasses or mis-implements that check, including under concurrency.
 */
class AccountStatusDbIT extends IntegrationTestBase {

    private static final String NOT_ACTIVE = "LC009";

    private final DataSource appDs = appDataSource();
    private final LedgerSql db = new LedgerSql(appDs, ownerDataSource(), superuserDataSource());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @AfterEach
    void stopExecutor() {
        executor.shutdownNow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"FROZEN", "CLOSED"})
    void everyPostingTypeIsRejectedOnANonActiveAccount(String status) {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 10_000);
        UUID other = db.account(db.user());
        UUID original = db.post("DEPOSIT", db.sysFunding(), a, 1_000, admin);

        setStatus(a, status);

        assertSqlState(() -> db.post("DEPOSIT", db.sysFunding(), a, 100, admin), NOT_ACTIVE);
        assertSqlState(() -> db.post("TRANSFER", a, other, 100, alice), NOT_ACTIVE);
        assertSqlState(() -> db.post("WITHDRAWAL", a, db.sysPayout(), 100, alice), NOT_ACTIVE);
        assertSqlState(() -> db.post("REVERSAL", a, db.sysFunding(), 1_000, admin, original), NOT_ACTIVE);
        // ... and the non-active account on the DESTINATION side of a transfer.
        UUID b = db.fundedAccount(db.user(), admin, 500);
        UUID bobOwner = db.superuser.queryForObject("SELECT owner_user_id FROM accounts WHERE id = ?", UUID.class, b);
        assertSqlState(() -> db.post("TRANSFER", b, a, 100, bobOwner), NOT_ACTIVE);

        assertThat(db.balance(a)).isEqualTo(11_000);
        assertThat(db.transactionsTouching(a)).isEqualTo(2);
    }

    @Test
    void reactivatedAccountCanPostAgain() {
        UUID admin = db.admin();
        UUID a = db.account(db.user());
        setStatus(a, "FROZEN");
        assertSqlState(() -> db.post("DEPOSIT", db.sysFunding(), a, 100, admin), NOT_ACTIVE);
        setStatus(a, "ACTIVE");
        db.post("DEPOSIT", db.sysFunding(), a, 100, admin);
        assertThat(db.balance(a)).isEqualTo(100);
    }

    /** A posting in progress holds its account locks: a freeze must wait for it to COMMIT. */
    @Test
    void freezeWaitsForAnOpenPostingToCommit() throws Exception {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        UUID funding = db.sysFunding();
        String app = "freeze-" + UUID.randomUUID();

        try (Connection posting = open()) {
            UUID txn = UUID.randomUUID();
            insertDeposit(posting, txn, funding, account, 700, admin);   // stays open, locks held

            Future<?> freeze = executor.submit(() -> {
                try (Connection c = open()) {
                    setApplicationName(c, app);
                    try (PreparedStatement ps = c.prepareStatement("UPDATE accounts SET status = 'FROZEN' WHERE id = ?")) {
                        ps.setObject(1, account);
                        ps.executeUpdate();
                    }
                    c.commit();
                }
                return null;
            });

            awaitBlockedOnLock(app);
            assertThat(freeze.isDone()).as("the freeze must wait for the posting").isFalse();

            posting.commit();
            freeze.get(10, TimeUnit.SECONDS);
        }

        assertThat(db.status(account)).isEqualTo("FROZEN");
        assertThat(db.balance(account)).isEqualTo(700); // the posting committed first
    }

    /** The other order: a freeze in progress makes a posting wait, which then fails with LC009. */
    @Test
    void postingWaitsForAnOpenFreezeThenFails() throws Exception {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        UUID funding = db.sysFunding();
        String app = "posting-" + UUID.randomUUID();

        try (Connection freeze = open()) {
            try (PreparedStatement ps = freeze.prepareStatement("UPDATE accounts SET status = 'FROZEN' WHERE id = ?")) {
                ps.setObject(1, account);
                ps.executeUpdate();                                       // stays open, row lock held
            }

            Future<?> posting = executor.submit(() -> {
                try (Connection c = open()) {
                    setApplicationName(c, app);
                    insertDeposit(c, UUID.randomUUID(), funding, account, 700, admin);
                    c.commit();
                }
                return null;
            });

            awaitBlockedOnLock(app);
            assertThat(posting.isDone()).as("the posting must wait for the freeze").isFalse();

            freeze.commit();
            assertThatThrownBy(() -> posting.get(10, TimeUnit.SECONDS))
                    .satisfies(e -> assertThat(SqlErrors.sqlState(e)).isEqualTo(NOT_ACTIVE));
        }

        assertThat(db.status(account)).isEqualTo("FROZEN");
        assertThat(db.balance(account)).isZero();
        assertThat(db.transactionsTouching(account)).isZero();
    }

    // ---- helpers -----------------------------------------------------------------------------------

    private void setStatus(UUID account, String status) {
        db.app.update("UPDATE accounts SET status = ? WHERE id = ?", status, account);
    }

    /** A manual-commit app-role connection; lock waits are capped so a broken test can't hang. */
    private Connection open() throws SQLException {
        Connection c = appDs.getConnection();
        c.setAutoCommit(false);
        try (Statement s = c.createStatement()) {
            s.execute("SET lock_timeout = '20s'");
        }
        return c;
    }

    private static void setApplicationName(Connection c, String name) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.execute("SET application_name = '" + name + "'");
        }
    }

    private static void insertDeposit(Connection c, UUID txn, UUID funding, UUID account, long amount, UUID admin)
            throws SQLException {
        try (PreparedStatement t = c.prepareStatement("""
                INSERT INTO transactions (id, reference, type, amount_paise, currency, source_account_id,
                    destination_account_id, initiated_by_user_id, idempotency_key)
                VALUES (?, ?, 'DEPOSIT', ?, 'INR', ?, ?, ?, ?)""")) {
            t.setObject(1, txn);
            t.setString(2, "RAW-" + txn);
            t.setLong(3, amount);
            t.setObject(4, funding);
            t.setObject(5, account);
            t.setObject(6, admin);
            t.setString(7, "raw-" + txn);
            t.executeUpdate();
        }
        try (PreparedStatement e = c.prepareStatement("""
                INSERT INTO journal_entries (transaction_id, account_id, direction, amount_paise)
                VALUES (?, ?, 'DEBIT', ?), (?, ?, 'CREDIT', ?)""")) {
            e.setObject(1, txn);
            e.setObject(2, funding);
            e.setLong(3, amount);
            e.setObject(4, txn);
            e.setObject(5, account);
            e.setLong(6, amount);
            e.executeUpdate();
        }
    }

    /** Polls pg_stat_activity until the session named {@code applicationName} is waiting on a lock. */
    private void awaitBlockedOnLock(String applicationName) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            Integer waiting = db.superuser.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE application_name = ? AND wait_event_type = 'Lock'",
                    Integer.class, applicationName);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Session " + applicationName + " never blocked on a lock");
    }
}
