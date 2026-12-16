package com.ledgercore.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.PostingOutcome.Posted;
import com.ledgercore.ledger.PostingOutcome.Rejected;
import com.ledgercore.support.IntegrationTestBase;
import com.ledgercore.support.LedgerSql;

/** {@link LedgerPostingService} against real PostgreSQL, inside the application's own transactions. */
class LedgerPostingServiceIT extends IntegrationTestBase {

    @Autowired
    private LedgerPostingService posting;

    @Autowired
    private LedgerRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final LedgerSql db = new LedgerSql(appDataSource(), ownerDataSource(), superuserDataSource());

    @Test
    void postingOutsideATransactionIsRefused() {
        UUID admin = db.admin();
        UUID account = db.account(db.user());
        assertThatThrownBy(() -> posting.post(deposit(account, 100, admin)))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(db.transactionsTouching(account)).isZero();
    }

    @Test
    void postsTwoDerivedLegsAndTheDatabaseMovesTheBalances() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.account(alice);
        UUID b = db.account(db.user());

        Posted deposit = (Posted) inTransaction(deposit(a, 5_000, admin));
        Posted transfer = (Posted) inTransaction(new PostingRequest(TransactionType.TRANSFER, a, b, 1_200, alice,
                "k-" + UUID.randomUUID(), "rent", null));

        assertThat(deposit.reference()).matches("TXN-\\d{8}-[0-9A-Z]{10}");
        assertThat(repository.findEntries(transfer.transactionId()))
                .extracting(JournalEntryView::direction, JournalEntryView::accountId, JournalEntryView::amountPaise)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(EntryDirection.DEBIT, a, 1_200L),
                        org.assertj.core.groups.Tuple.tuple(EntryDirection.CREDIT, b, 1_200L));
        TransactionView view = repository.findTransaction(transfer.transactionId()).orElseThrow();
        assertThat(view.status()).isEqualTo("POSTED");
        assertThat(view.description()).isEqualTo("rent");

        assertThat(db.balance(a)).isEqualTo(3_800).isEqualTo(db.journalBalance(a));
        assertThat(db.balance(b)).isEqualTo(1_200).isEqualTo(db.journalBalance(b));
        assertThat(db.globalSum()).isZero();
    }

    @Test
    void insufficientFundsIsReturnedNotThrownAndNothingIsWritten() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.account(alice);
        UUID b = db.account(db.user());
        inTransaction(deposit(a, 100, admin));

        PostingOutcome outcome = inTransaction(new PostingRequest(TransactionType.TRANSFER, a, b, 101, alice,
                "k-" + UUID.randomUUID(), null, null));

        assertThat(outcome).isEqualTo(new Rejected(LedgerErrorCodes.INSUFFICIENT_FUNDS, "Insufficient funds."));
        assertThat(db.balance(a)).isEqualTo(100);
        assertThat(db.transactionsTouching(b)).isZero();
    }

    @Test
    void exactBalanceCanBeSpent() {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID a = db.account(alice);
        inTransaction(deposit(a, 100, admin));
        assertThat(inTransaction(new PostingRequest(TransactionType.WITHDRAWAL, a, db.sysPayout(), 100, alice,
                "k-" + UUID.randomUUID(), null, null))).isInstanceOf(Posted.class);
        assertThat(db.balance(a)).isZero();
    }

    @Test
    void postingAgainstAFrozenAccountIsRejected() {
        UUID admin = db.admin();
        UUID a = db.account(db.user());
        db.app.update("UPDATE accounts SET status = 'FROZEN' WHERE id = ?", a);

        assertThat(inTransaction(deposit(a, 100, admin)))
                .isEqualTo(new Rejected(LedgerErrorCodes.ACCOUNT_NOT_ACTIVE, "Both accounts must be ACTIVE."));
        assertThat(db.transactionsTouching(a)).isZero();
    }

    @Test
    void unknownAccountIsNotFound() {
        UUID admin = db.admin();
        assertThatThrownBy(() -> inTransaction(deposit(UUID.randomUUID(), 100, admin)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private PostingRequest deposit(UUID account, long amount, UUID admin) {
        return new PostingRequest(TransactionType.DEPOSIT, db.sysFunding(), account, amount, admin,
                "k-" + UUID.randomUUID(), null, null);
    }

    private PostingOutcome inTransaction(PostingRequest request) {
        return new TransactionTemplate(transactionManager).execute(s -> posting.post(request));
    }
}
