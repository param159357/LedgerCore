package com.ledgercore.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.ledgercore.ledger.LedgerErrorCodes;
import com.ledgercore.ledger.PostingResult;
import com.ledgercore.support.IntegrationTestBase;
import com.ledgercore.support.LedgerSql;

/**
 * Concurrency proofs on real PostgreSQL (Scenario B and lock ordering). Requests go through
 * {@link TransferFacade}, the same path as the controllers, from many threads released at the same
 * instant by a {@link CountDownLatch} start gate.
 */
class ConcurrentMoneyMovementIT extends IntegrationTestBase {

    @Autowired
    private TransferFacade facade;

    private final LedgerSql db = new LedgerSql(appDataSource(), ownerDataSource(), superuserDataSource());

    /**
     * Scenario B: ₹10,000 in the account, two ₹7,000 withdrawals at the same moment. Exactly one may
     * succeed. Repeated 5 times (Day 4 acceptance: "repeatedly").
     */
    @RepeatedTest(5)
    void twoConcurrentWithdrawalsCannotOverspend() throws Exception {
        UUID alice = db.user();
        UUID account = db.fundedAccount(alice, db.admin(), 1_000_000);

        List<Object> results = runConcurrently(2, i -> () -> facade.withdraw(alice,
                new WithdrawalRequest(account, 700_000L, "scenario B"), "b-" + UUID.randomUUID()));

        assertThat(count(results, PostingResult.Posted.class)).isEqualTo(1);
        assertThat(rejections(results)).containsExactly(LedgerErrorCodes.INSUFFICIENT_FUNDS);
        assertThat(db.balance(account)).isEqualTo(300_000).isEqualTo(db.journalBalance(account));
    }

    /** Scenario B (stress): 50 × ₹500 from ₹10,000 → exactly 20 succeed, balance 0, never negative. */
    @Test
    void fiftyConcurrentWithdrawalsDrainTheAccountExactly() throws Exception {
        UUID alice = db.user();
        UUID account = db.fundedAccount(alice, db.admin(), 1_000_000);

        List<Object> results = runConcurrently(50, i -> () -> facade.withdraw(alice,
                new WithdrawalRequest(account, 50_000L, "stress"), "s-" + UUID.randomUUID()));

        assertThat(count(results, PostingResult.Posted.class)).isEqualTo(20);
        assertThat(rejections(results)).hasSize(30).containsOnly(LedgerErrorCodes.INSUFFICIENT_FUNDS);
        assertThat(db.balance(account)).isZero().isEqualTo(db.journalBalance(account));
        assertThat(db.globalSum()).isZero();
    }

    /**
     * 100 transfers at once, half A→B and half B→A. Locking "source first" would deadlock; locking
     * both accounts in id order in ONE statement can't. No error may surface and no money may appear
     * or vanish.
     */
    @Test
    void oppositeDirectionTransfersNeverDeadlockAndConserveMoney() throws Exception {
        UUID admin = db.admin();
        UUID alice = db.user();
        UUID bob = db.user();
        UUID a = db.fundedAccount(alice, admin, 100_000);
        UUID b = db.fundedAccount(bob, admin, 100_000);

        List<Object> results = runConcurrently(100, i -> i % 2 == 0
                ? () -> facade.transfer(alice, new TransferRequest(a, b, null, 100L, "a→b"), "ab-" + UUID.randomUUID())
                : () -> facade.transfer(bob, new TransferRequest(b, a, null, 100L, "b→a"), "ba-" + UUID.randomUUID()));

        assertThat(results).allSatisfy(r -> assertThat(r).isInstanceOf(PostingResult.Posted.class));
        assertThat(db.balance(a) + db.balance(b)).isEqualTo(200_000);
        assertThat(db.balance(a)).isEqualTo(100_000).isEqualTo(db.journalBalance(a));
        assertThat(db.balance(b)).isEqualTo(100_000).isEqualTo(db.journalBalance(b));
    }

    // ---- helpers ---------------------------------------------------------------------------------------

    interface TaskFactory {
        Callable<PostingResult> task(int index);
    }

    /** Starts {@code n} tasks that all wait on one latch, releases them together, returns results or exceptions. */
    private static List<Object> runConcurrently(int n, TaskFactory factory) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<PostingResult> task = factory.task(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return task.call();
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            // An exception (deadlock 40P01, lock timeout 55P03, ...) is a test failure, not a rejection.
            assertThat(results).noneMatch(Exception.class::isInstance);
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static long count(List<Object> results, Class<?> type) {
        return results.stream().filter(type::isInstance).count();
    }

    private static List<String> rejections(List<Object> results) {
        return results.stream()
                .filter(PostingResult.Rejected.class::isInstance)
                .map(r -> ((PostingResult.Rejected) r).code())
                .toList();
    }
}
