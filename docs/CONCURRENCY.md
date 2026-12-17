# LedgerCore — Concurrency

> Locking (Day 4) is implemented and proven on real PostgreSQL. Retries and idempotency under concurrency follow on Day 5.

## The problem

Two requests that touch the same account at the same moment must behave as if they ran one after the other. Example from the spec: an account holds ₹10,000 and two ₹7,000 withdrawals arrive together. **Exactly one may succeed, and the balance must never go negative.**

Without locking, both requests read ₹10,000, both pass the balance check, and both debit (a lost update).

## Isolation level and locks (D14)

- **READ COMMITTED** (PostgreSQL's default) + **explicit pessimistic row locks**:
  ```sql
  SELECT id, status, balance_paise, allow_negative, currency
    FROM accounts
   WHERE id IN (:source, :destination)
   ORDER BY id
     FOR UPDATE;
  ```
- The second request waits on the row lock until the first commits, then reads the **new** balance and is rejected cleanly (`422 INSUFFICIENT_FUNDS`).
- Backstop: `CHECK (allow_negative OR balance_paise >= 0)` fails with `23514` if the application check were ever wrong.
- **Why not SERIALIZABLE?** Also correct, but conflicting transactions abort with `40001` and must be retried. Pessimistic locks make the hot path wait instead of fail, so behaviour is deterministic. Taught on Day 4.

## Timeline: two ₹7,000 withdrawals from ₹10,000 (Scenario B)

```mermaid
sequenceDiagram
    participant T1 as Withdrawal 1
    participant DB as PostgreSQL
    participant T2 as Withdrawal 2
    T1->>DB: BEGIN; SELECT … WHERE id IN (acct, SYS_PAYOUT) ORDER BY id FOR UPDATE
    DB-->>T1: rows locked, balance = 1,000,000
    T2->>DB: BEGIN; SELECT … ORDER BY id FOR UPDATE
    Note over T2,DB: blocks on acct's row lock (waits, doesn't fail)
    T1->>DB: 1,000,000 − 700,000 ≥ 0 → INSERT transaction + DEBIT/CREDIT legs
    Note over DB: trigger sets balance = 300,000
    T1->>DB: audit TRANSACTION_POSTED; COMMIT
    DB-->>T1: 201
    DB-->>T2: lock granted; row re-read: balance = 300,000
    T2->>DB: 300,000 − 700,000 < 0 → Rejected(INSUFFICIENT_FUNDS)
    T2->>DB: audit TRANSACTION_REJECTED; COMMIT
    DB-->>T2: 422
```

Without the lock, both would read 1,000,000 ("check-then-act"), both would pass the check, and the second update would be lost. Under READ COMMITTED, a row read with `FOR UPDATE` after waiting is the **latest committed** version, which is why T2 sees 300,000. If the application check were ever wrong, the `CHECK (allow_negative OR balance_paise >= 0)` on the trigger's update would still fail the second posting with `23514`.

**Why `FOR UPDATE` and not `@Version`?** Optimistic locking would let both read, then fail one at write time with a conflict the client must retry. For a hot balance row that means many retries, and the read-then-check still happens on stale data until the write. Pessimistic locking makes the second request simply wait and then decide on the true balance.

## Lock ordering prevents deadlocks (C5)

- Transfer A→B and transfer B→A, each locking "source first", can deadlock: each holds one row and waits for the other.
- Fix: **lock every involved account in one statement, ordered by `id`.** Both transactions then lock in the same order; one simply waits.
- System accounts (`SYS_FUNDING`, `SYS_PAYOUT`) are always in the lock set. The balance trigger updates rows in leg order (DEBIT then CREDIT), which is not id order, but because the `FOR UPDATE` locks are already held, the trigger's updates never wait.
- The C6.1 transaction trigger also takes `FOR NO KEY UPDATE` locks in id order: a no-op on the app path, a guard for any path that bypasses the service.

## Deadlock and serialization retries

- A non-transactional **facade** calls the `@Transactional` service and retries the **whole** transaction on SQLSTATE `40P01` (deadlock) or `40001` (serialization failure): max 3 attempts, exponential backoff with jitter.
- Retrying *inside* a transaction is impossible: after an error PostgreSQL aborts the transaction.
- Safe because idempotency is part of the same transaction: an attempt that rolled back left nothing behind.

## Lock wait cap

- Every pooled connection runs `SET lock_timeout = '5s'` (Hikari `connection-init-sql`). **Implemented and tested on Day 1** (`ApplicationContextIT.lockTimeoutIsSetOnEveryPooledConnection`).
- A timeout (`55P03`) is **not** retried in-process: it returns `503 LOCK_TIMEOUT`, or `409 IDEMPOTENCY_REQUEST_IN_PROGRESS` while waiting on the idempotency insert. Clients retry with the same key.

## Idempotency under concurrency (C7)

All in the **same** DB transaction as the posting:

1. `INSERT INTO idempotency_records (...) VALUES (..., 'IN_PROGRESS', ...) ON CONFLICT (user_id, idempotency_key) DO NOTHING RETURNING id`
2. Row returned → first request: post, then complete the record (201 + body, or the 422 rejection) and commit.
3. No row → the key exists: different `request_hash` → `409 IDEMPOTENCY_KEY_REUSED`; COMPLETED → replay the stored response with `Idempotent-Replayed: true`.
4. **Concurrent duplicate:** request #2's insert waits on the unique index until #1 finishes. If #1 commits, #2 replays; if #1 rolls back, #2 becomes the first request. Capped by `lock_timeout` → 409 in progress.

Second permanent guard: `UNIQUE (initiated_by_user_id, idempotency_key)` on `transactions`. Redis is **not** involved.

## Known contention limitation

Every deposit locks `SYS_FUNDING` and every withdrawal locks `SYS_PAYOUT`, so these run one at a time on one row each. Correctness is unaffected; throughput is measured on Day 10. Possible later mitigations (not built): several funding/payout sub-accounts, or deriving system balances from the journal.

## Tests that prove this

| Test | Day | Proves |
|---|---|---|
| `ConcurrentMoneyMovementIT.twoConcurrentWithdrawalsCannotOverspend` ✅ | 4 | 2 × ₹7,000 on ₹10,000 → exactly one 201 and one `INSUFFICIENT_FUNDS`; balance 300,000 = journal sum (`CountDownLatch` start gate, `@RepeatedTest(5)`; class run 5 times in a row) |
| `ConcurrentMoneyMovementIT.fiftyConcurrentWithdrawalsDrainTheAccountExactly` ✅ | 4 | 50 × ₹500 on ₹10,000 → exactly 20 succeed, balance 0, global sum 0 |
| `ConcurrentMoneyMovementIT.oppositeDirectionTransfersNeverDeadlockAndConserveMoney` ✅ | 4 | 100 concurrent A→B / B→A → all succeed, no `40P01`, A + B unchanged |
| `AuditOnRollbackIT` ✅ | 4 | failure after the journal insert → nothing persisted; `TRANSACTION_FAILED` audited in its own transaction |
| `IdempotencyConcurrencyIT` | 5 | 20 concurrent same-key requests → one transaction; lock timeout → 409 |
| `BalanceCheckSnapshotIT` | 6 | check during 20 concurrent transfers → 0 false discrepancies |

## Proven on Day 3: account status vs. an in-flight posting

`AccountStatusDbIT` runs two real PostgreSQL sessions as `ledgercore_app`:
- **Posting first:** session A inserts a posting on account C1 and stays open. Session B's `UPDATE accounts SET status = 'FROZEN'` on C1 **waits** (seen as `wait_event_type = 'Lock'` in `pg_stat_activity`) until A commits; the deposit is kept and C1 ends FROZEN.
- **Freeze first:** B freezes C1 and stays open. A's posting waits on the C6.1 trigger's `FOR NO KEY UPDATE`, then, after B commits, re-reads C1 and fails with `LC009`. Nothing is posted.

So a posting can never commit against an account whose freeze committed first, whether or not the application's own check ran.
