package com.ledgercore.ledger;

import static com.ledgercore.support.LedgerSql.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ledgercore.support.IntegrationTestBase;
import com.ledgercore.support.LedgerSql;

/**
 * The C6 invariants, proven by attacking PostgreSQL directly with raw SQL as {@code ledgercore_app}
 * (the application's own role). No Java service is involved: if these pass, a bug or SQL injection
 * in the application still can't write an unbalanced, mis-shaped or late-appended posting.
 */
class LedgerDatabaseRulesIT extends IntegrationTestBase {

    private static final String UNBALANCED = "LC001";
    private static final String LATE_LEG = "LC002";
    private static final String TYPE_RULE = "LC004";
    private static final String LEG_MISMATCH = "LC005";
    private static final String BALANCE_GUARD = "LC006";
    private static final String PERMISSION_DENIED = "42501";
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";

    private final LedgerSql db = new LedgerSql(appDataSource(), ownerDataSource(), superuserDataSource());

    // ---- valid postings ----------------------------------------------------------------------------

    @Test
    void balancedTwoLegPostingSucceedsAndMovesBalances() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID bob = db.user();
        UUID a = db.fundedAccount(alice, admin, 10_000);
        UUID b = db.account(bob);

        db.post("TRANSFER", a, b, 2_500, alice);
        db.post("WITHDRAWAL", b, db.sysPayout(), 500, bob);

        assertThat(db.balance(a)).isEqualTo(7_500);
        assertThat(db.balance(b)).isEqualTo(2_000);
        assertThat(db.balance(a)).isEqualTo(db.journalBalance(a));
        assertThat(db.balance(b)).isEqualTo(db.journalBalance(b));
        assertThat(db.balance(db.sysFunding())).isEqualTo(db.journalBalance(db.sysFunding()));
        assertThat(db.balance(db.sysPayout())).isEqualTo(db.journalBalance(db.sysPayout()));
        // Every posting balances, so all balances together always sum to exactly 0.
        assertThat(db.globalSum()).isZero();
    }

    @Test
    void postingTxidIsForcedByTheTrigger() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        UUID txn = db.post("DEPOSIT", db.sysFunding(), account, 100, admin);
        // The app never sends posting_txid; the trigger fills it with the creating DB transaction's id.
        Long txid = db.superuser.queryForObject("SELECT posting_txid FROM transactions WHERE id = ?", Long.class, txn);
        assertThat(txid).isPositive();
    }

    // ---- Scenario D and incomplete postings ---------------------------------------------------

    @Test
    void scenarioD_creditLegOfTheWrongAmountIsRejected() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        UUID b = db.account(db.user());

        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "TRANSFER", a, b, 100, alice);
            db.insertEntry(j, txn, "DEBIT", a, 100);
            db.insertEntry(j, txn, "CREDIT", b, 90);
        }), LEG_MISMATCH);

        assertNothingPersisted(a, b, 1_000, 0);
    }

    @Test
    void scenarioD_debitOnlyPostingFailsAtCommit() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        UUID b = db.account(db.user());

        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "TRANSFER", a, b, 100, alice);
            db.insertEntry(j, txn, "DEBIT", a, 100);
        }), UNBALANCED);

        assertNothingPersisted(a, b, 1_000, 0);
    }

    @Test
    void transactionWithZeroEntriesFailsAtCommit() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        assertSqlState(() -> db.inAppTransaction(
                j -> db.insertTransaction(j, "DEPOSIT", db.sysFunding(), account, 100, admin)), UNBALANCED);
        assertThat(db.transactionsTouching(account)).isZero();
    }

    @Test
    void singleCreditLegFailsAtCommit() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "DEPOSIT", db.sysFunding(), account, 100, admin);
            db.insertEntry(j, txn, "CREDIT", account, 100);
        }), UNBALANCED);
        assertThat(db.transactionsTouching(account)).isZero();
        assertThat(db.balance(account)).isZero();
    }

    @Test
    void legsCannotBeAppendedToAnAlreadyCommittedTransaction() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        UUID txn = db.post("DEPOSIT", db.sysFunding(), account, 100, admin);

        // A balanced pair, but in a LATER database transaction than the one that created txn.
        assertSqlState(() -> db.inAppTransaction(j -> {
            db.insertEntry(j, txn, "DEBIT", db.sysFunding(), 100);
            db.insertEntry(j, txn, "CREDIT", account, 100);
        }), LATE_LEG);
        assertThat(db.entriesOn(account)).isEqualTo(1);
        assertThat(db.balance(account)).isEqualTo(100);
    }

    // ---- balanced but semantically invalid ----------------------------------------------------

    @Test
    void aThirdLegIsRejectedByTheOneLegPerDirectionConstraint() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "DEPOSIT", db.sysFunding(), account, 100, admin);
            db.insertEntry(j, txn, "DEBIT", db.sysFunding(), 100);
            db.insertEntry(j, txn, "CREDIT", account, 100);
            db.insertEntry(j, txn, "DEBIT", db.sysFunding(), 100);
        }), UNIQUE_VIOLATION);
        assertThat(db.transactionsTouching(account)).isZero();
    }

    @Test
    void halfAmountLegsAreRejected() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "DEPOSIT", db.sysFunding(), account, 100, admin);
            db.insertEntry(j, txn, "DEBIT", db.sysFunding(), 50);
            db.insertEntry(j, txn, "CREDIT", account, 50);
        }), LEG_MISMATCH);
        assertThat(db.transactionsTouching(account)).isZero();
    }

    @Test
    void aDebitOnAnUnrelatedAccountIsRejected() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        UUID b = db.account(db.user());
        UUID victim = db.fundedAccount(db.user(), admin, 1_000);

        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "TRANSFER", a, b, 100, alice);
            db.insertEntry(j, txn, "DEBIT", victim, 100);
            db.insertEntry(j, txn, "CREDIT", b, 100);
        }), LEG_MISMATCH);
        assertThat(db.balance(victim)).isEqualTo(1_000);
        assertNothingPersisted(a, b, 1_000, 0);
    }

    @Test
    void swappedDirectionsAreRejected() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        UUID b = db.fundedAccount(db.user(), admin, 1_000);

        assertSqlState(() -> db.inAppTransaction(j -> {
            UUID txn = db.insertTransaction(j, "TRANSFER", a, b, 100, alice);
            db.insertEntry(j, txn, "CREDIT", a, 100);
            db.insertEntry(j, txn, "DEBIT", b, 100);
        }), LEG_MISMATCH);
        assertNothingPersisted(a, b, 1_000, 1_000);
    }

    // ---- invalid account mappings (C6.1, LC004) -------------------------------------------------

    @Test
    void depositMustComeFromSysFundingIntoACustomerAccountByAnAdmin() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID funded = db.fundedAccount(alice, admin, 1_000);
        UUID target = db.account(db.user());

        assertTypeRule("DEPOSIT", funded, target, admin);            // from a customer account
        assertTypeRule("DEPOSIT", db.sysPayout(), target, admin);    // from SYS_PAYOUT
        assertTypeRule("DEPOSIT", db.sysFunding(), target, alice);   // initiated by a USER
        assertTypeRule("DEPOSIT", db.sysFunding(), db.sysPayout(), admin); // into a system account
    }

    @Test
    void withdrawalMustGoToSysPayout() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        assertTypeRule("WITHDRAWAL", a, db.account(db.user()), alice);
    }

    @Test
    void transferMustBeBetweenCustomersAndInitiatedByTheSourceOwner() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID mallory = db.user();
        UUID a = db.fundedAccount(alice, admin, 1_000);
        UUID b = db.account(db.user());

        assertTypeRule("TRANSFER", a, db.sysFunding(), alice);  // into SYS_FUNDING
        assertTypeRule("TRANSFER", a, b, mallory);              // not the source's owner
        assertTypeRule("TRANSFER", a, b, admin);                // admins can't move customer money either
    }

    @Test
    void reversalMustMirrorANonReversalOriginal() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.account(alice);
        UUID deposit = db.post("DEPOSIT", db.sysFunding(), a, 1_000, admin);

        // Not mirrored (same direction as the original), wrong amount, initiated by a USER.
        assertSqlState(() -> db.post("REVERSAL", db.sysFunding(), a, 1_000, admin, deposit), TYPE_RULE);
        assertSqlState(() -> db.post("REVERSAL", a, db.sysFunding(), 999, admin, deposit), TYPE_RULE);
        assertSqlState(() -> db.post("REVERSAL", a, db.sysFunding(), 1_000, alice, deposit), TYPE_RULE);

        // The exact mirror works once; a second reversal of the same original hits the UNIQUE.
        UUID reversal = db.post("REVERSAL", a, db.sysFunding(), 1_000, admin, deposit);
        assertThat(db.balance(a)).isZero();
        assertSqlState(() -> db.post("REVERSAL", a, db.sysFunding(), 1_000, admin, deposit), UNIQUE_VIOLATION);
        // A reversal of a reversal is refused.
        assertSqlState(() -> db.post("REVERSAL", db.sysFunding(), a, 1_000, admin, reversal), TYPE_RULE);
    }

    // ---- overdraft and the balance projection (C6.3) --------------------------------------------

    @Test
    void rawLegsThatWouldOverdrawACustomerFailOnTheCheckConstraint() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.fundedAccount(alice, admin, 100);
        UUID b = db.account(db.user());
        // The application check is bypassed; the CHECK on accounts catches it when the trigger applies the leg.
        assertSqlState(() -> db.post("TRANSFER", a, b, 101, alice), CHECK_VIOLATION);
        assertNothingPersisted(a, b, 100, 0);
    }

    @Test
    void appRoleCannotUpdateBalanceDirectly() {
        UUID account = db.account(db.user());
        assertSqlState(() -> db.app.update("UPDATE accounts SET balance_paise = 999 WHERE id = ?", account),
                PERMISSION_DENIED);
    }

    @Test
    void evenTheSuperuserCannotUpdateBalanceWithATopLevelStatement() {
        UUID account = db.account(db.user());
        assertSqlState(() -> db.superuser.update("UPDATE accounts SET balance_paise = 999 WHERE id = ?", account),
                BALANCE_GUARD);
        assertSqlState(() -> db.owner.update("UPDATE accounts SET balance_paise = 999 WHERE id = ?", account),
                BALANCE_GUARD);
        assertThat(db.balance(account)).isZero();
    }

    @Test
    void accountsMustBeCreatedWithBalanceZero() {
        UUID user = db.user();
        // The app role can't even name the column (42501); the owner can, and hits the guard trigger.
        assertSqlState(() -> db.owner.update(
                "INSERT INTO accounts (id, account_number, owner_user_id, currency, balance_paise) "
                        + "VALUES (?, ?, ?, 'INR', 500)", UUID.randomUUID(),
                        "TB" + UUID.randomUUID().toString().replace("-", "").substring(0, 15), user),
                BALANCE_GUARD);
    }

    @Test
    void statusChangesStillWorkBecauseTheyDoNotTouchTheBalance() {
        UUID account = db.account(db.user());
        db.app.update("UPDATE accounts SET status = 'FROZEN' WHERE id = ?", account);
        assertThat(db.status(account)).isEqualTo("FROZEN");
    }

    // ---- helpers ---------------------------------------------------------------------------------

    private void assertTypeRule(String type, UUID source, UUID destination, UUID initiator) {
        int before = db.transactionsTouching(destination);
        assertSqlState(() -> db.post(type, source, destination, 100, initiator), TYPE_RULE);
        assertThat(db.transactionsTouching(destination)).isEqualTo(before);
    }

    /** Neither account gained a transaction, a leg or a balance change beyond its funding deposit. */
    private void assertNothingPersisted(UUID a, UUID b, long expectedA, long expectedB) {
        assertThat(db.balance(a)).isEqualTo(expectedA);
        assertThat(db.balance(b)).isEqualTo(expectedB);
        assertThat(db.journalBalance(a)).isEqualTo(expectedA);
        assertThat(db.journalBalance(b)).isEqualTo(expectedB);
        assertThat(db.transactionsTouching(b)).isEqualTo(expectedB == 0 ? 0 : 1);
    }
}
