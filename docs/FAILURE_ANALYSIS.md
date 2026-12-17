# LedgerCore — Failure Analysis

For each of the seven problems in the spec (master plan B1): what goes wrong, which mechanism prevents it, and which test will prove it. Every database guarantee is proven against **real PostgreSQL via Testcontainers**, never with Mockito.

> Status after Day 4: the ledger invariants, append-only history, balance protection, atomic rollback and concurrent overspending are implemented and proven. "✅ Day N" marks what already exists; other tests arrive on the days shown.

## 1. Server failure during a transfer → incomplete records

- **What goes wrong:** the process dies after debiting the source but before crediting the destination; money vanishes.
- **Prevention:**
  - The whole posting (transaction row, both legs, balance updates, idempotency record, audit, outbox) is **one PostgreSQL transaction**. A crash before COMMIT rolls everything back; PostgreSQL's WAL makes a committed transaction durable.
  - Deferred constraint triggers check at COMMIT that every transaction has exactly two balanced legs (`LC001`) (✅ Day 3).
- **Proof:** `LedgerDatabaseRulesIT.scenarioD_debitOnlyPostingFailsAtCommit`, `transactionWithZeroEntriesFailsAtCommit`, `singleCreditLegFailsAtCommit` (✅ Day 3); `AuditOnRollbackIT` (✅ Day 4: failure after the journal insert → nothing persisted, `TRANSACTION_FAILED` audited); `CrashRecoveryIT` (Day 5, scenario C).

## 2. Repeated API requests → duplicate payments

- **What goes wrong:** the client times out and retries; the server posts twice.
- **Prevention:** `Idempotency-Key` header; `UNIQUE (user_id, idempotency_key)` on `idempotency_records`; request fingerprint (SHA-256) → 409 on a reused key with a different payload; stored responses replayed; records permanent; second guard `UNIQUE (initiated_by_user_id, idempotency_key)` on `transactions`.
- **Proof:** `IdempotencyIT` (A), `IdempotencyConcurrencyIT`, `IdempotencyDurabilityIT` (J), `StoredRejectionIT` (Day 5).

## 3. Concurrent withdrawals → overspending

- **What goes wrong:** two withdrawals both read the old balance and both succeed.
- **Prevention:** `SELECT … FOR UPDATE` on all involved accounts in id order (D14, C5); balance check after locking; `CHECK (allow_negative OR balance_paise >= 0)` as a database backstop; `lock_timeout = 5s` (✅ Day 1).
- **Proof:** `ConcurrentMoneyMovementIT` (✅ Day 4, Scenario B: 2 × ₹7,000 repeated, 50-thread stress, 100 opposite-direction transfers without deadlock); `ApplicationContextIT.lockTimeoutIsSetOnEveryPooledConnection` (✅ Day 1).

## 4. Internal records don't match external settlement

- **What goes wrong:** the bank/processor settlement file disagrees with our ledger and nobody notices.
- **Prevention:** CSV reconciliation (Day 7): MISSING, DUPLICATE, AMOUNT_MISMATCH, UNEXPECTED and INVALID results stored per line; `file_sha256 UNIQUE` (safe to retry); partial unique indexes stop the same transaction or external record matching twice across batches.
- **Proof:** `ReconciliationIT` (F), `ReconciliationDuplicatesIT` (M).

## 5. Modifying historical transactions → unreliable audit

- **What goes wrong:** someone "fixes" a past entry with UPDATE/DELETE; the history no longer explains the balances.
- **Prevention:** append-only triggers on `transactions`, `journal_entries`, `audit_logs` (`LC003`); the app role has only SELECT/INSERT on them (✅ role split Day 1, grants from Day 3); corrections are **reversal transactions** that mirror the original (D4, D6).
- **Proof:** `AppendOnlyIT` (Scenario E: `42501` for the app role, `LC003` even for the owner) and `GrantMatrixIT` (✅ Day 3); `LedgerDatabaseRulesIT.reversalMustMirrorANonReversalOriginal` (✅ Day 3, database rule); `ReversalIntegrityIT` (Day 6).

## 6. Incorrect balance calculations

- **What goes wrong:** the stored balance drifts from the real sum of entries; floating-point rounding errors.
- **Prevention:**
  - Money is `BIGINT` paise / Java `long` with `Math.addExact` (✅ Day 1: `Money`, `MoneyTest`).
  - The balance projection is written only by a DB trigger on journal insert (D7); the app role can't UPDATE it.
  - Ledger invariants enforced by PostgreSQL: exactly two legs, debit = credit = amount, correct accounts per type (`LC001`, `LC004`, `LC005`).
  - Day 6 balance check recomputes every balance from the journal and checks the global sum is 0.
- **Proof:** `MoneyTest` (✅ Day 1); `LedgerDatabaseRulesIT` (✅ Day 3: Scenario D, balanced-but-invalid legs, LC004 account mappings, `42501`/`LC006` balance protection, balance = journal sum, global sum 0); `LedgerPostingServiceIT` (✅ Day 3); `BalanceCheckSnapshotIT` (Day 6).

## 7. Suspicious patterns go undetected

- **What goes wrong:** velocity abuse, repeated failed attempts or unusually large transactions pass unnoticed.
- **Prevention:** rule-based risk engine (Day 8) fed by a **transactional outbox**, so every committed posting or rejection is evaluated even after a crash; idempotent consumer (`UNIQUE (source_outbox_event_id, rule_code)`); thresholds configurable; flags, doesn't block (D10).
- **Proof:** `OutboxRecoveryIT` (K), `OutboxConcurrencyIT`, `OutboxRetryIT`.

## Cross-cutting: unauthorized access and privilege misuse

- **Prevention:** JWT auth with roles (Day 2); identity taken from the token, never the request body; other users' resources → 404 (D11); the application connects as the restricted `ledgercore_app` role, never as owner or superuser (✅ Day 1); column-level grants and integrity triggers (`LC008`).
- **Proof:** `ApplicationContextIT.applicationConnectsAsRestrictedAppRole` and `rolesMatchTheInitScript` (✅ Day 1), `AccountIT` / `AuthIT` (G, ✅ Day 2), `AccountDatabaseRulesIT` (O, account integrity, ✅ Day 2), `GrantMatrixIT` (✅ Day 3), `AccountStatusDbIT` (`LC009`, ✅ Day 3).

## Known limitations

- A PostgreSQL superuser can disable triggers and bypass every rule; the app never connects as one, and the Day 6 balance check detects resulting drift.
- `ledgercore_owner` is trusted; the app process holds its password for Flyway.
- Full list in `PROGRESS.md`.
