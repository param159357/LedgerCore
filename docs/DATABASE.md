# LedgerCore — Database Design

PostgreSQL 16 is the source of truth. All money columns are `BIGINT` **paise**; all timestamps are `TIMESTAMPTZ DEFAULT now()`; all primary keys are `UUID DEFAULT gen_random_uuid()` (D1). The schema is created only by Flyway (`ddl-auto: validate`).

> Status after Day 1: **no tables yet.** This document is the approved target (master plan C3) that Days 2–8 implement. The roles from C6.6 already exist.

## ER diagram (target state after Day 8)

```mermaid
erDiagram
    users ||--o{ accounts : owns
    users ||--o{ transactions : initiates
    accounts ||--o{ journal_entries : "has legs"
    transactions ||--|{ journal_entries : "exactly 2 legs"
    transactions |o--o| transactions : "reverses (UNIQUE)"
    accounts ||--o{ transactions : "source / destination"
    users ||--o{ idempotency_records : sends
    transactions |o--o| idempotency_records : "result of"
    users |o--o{ audit_logs : "actor"
    users |o--o{ balance_check_runs : triggers
    users ||--o{ reconciliation_batches : uploads
    reconciliation_batches ||--o{ reconciliation_items : contains
    transactions |o--o{ reconciliation_items : "matched to"
    outbox_events ||--o{ risk_events : produces
    users ||--o{ risk_events : "flagged"

    users { uuid id PK; varchar email "unique lower()"; varchar password_hash; varchar full_name; varchar role "USER|ADMIN"; boolean enabled; timestamptz created_at }
    accounts { uuid id PK; varchar account_number UK; uuid owner_user_id FK; varchar type "CUSTOMER|SYSTEM"; varchar system_code UK; char currency "INR"; varchar status; bigint balance_paise; boolean allow_negative; bigint version }
    transactions { uuid id PK; varchar reference UK; varchar type; varchar status "POSTED"; bigint amount_paise; uuid source_account_id FK; uuid destination_account_id FK; uuid initiated_by_user_id FK; uuid reverses_transaction_id "FK UK"; varchar idempotency_key; bigint posting_txid }
    journal_entries { uuid id PK; uuid transaction_id FK; uuid account_id FK; varchar direction "DEBIT|CREDIT"; bigint amount_paise }
    idempotency_records { uuid id PK; uuid user_id FK; varchar idempotency_key; varchar operation; char request_hash; varchar status; int response_status; jsonb response_body; uuid transaction_id "FK UK" }
    audit_logs { uuid id PK; uuid actor_user_id FK; varchar action; varchar entity_type; uuid entity_id; jsonb details; varchar ip_address }
    balance_check_runs { uuid id PK; int accounts_checked; int discrepancy_count; bigint global_sum_paise; jsonb discrepancies; varchar status }
    reconciliation_batches { uuid id PK; varchar file_name; char file_sha256 UK; varchar status; int matched_count }
    reconciliation_items { uuid id PK; uuid batch_id FK; int line_number; varchar external_id; varchar transaction_reference; uuid matched_transaction_id FK; varchar result }
    risk_events { uuid id PK; varchar rule_code; varchar severity; uuid user_id FK; varchar reason; jsonb details; varchar status; uuid source_outbox_event_id FK }
    outbox_events { uuid id PK; varchar event_type; uuid aggregate_id; jsonb payload; varchar status; int attempts; timestamptz next_attempt_at }
```

## Tables

### `users` (Day 2, V1) — implemented
- **Why:** identity and authorization.
- **Keys/constraints:** unique index on `lower(email)` (case-insensitive uniqueness); `role CHECK IN ('USER','ADMIN')` default `USER` (D5).
- **Grants:** the app role may INSERT only `(id, email, password_hash, full_name, created_at)`, so it can never create an ADMIN or a disabled user through SQL. Admins come only from the owner-credential bootstrap.

### `accounts` (Day 2, V2) — implemented
- **Why:** customer and system accounts plus the balance projection (D7).
- **Constraints:** `currency = 'INR'`; `status IN (ACTIVE, FROZEN, CLOSED)`; `CHECK (allow_negative OR balance_paise >= 0)`; CUSTOMER rows must have an owner and no system code, SYSTEM rows the opposite; only SYSTEM rows may allow negative balances.
- **Index:** `(owner_user_id)` for "my accounts".
- **Protection:** `balance_paise` changes only through the journal trigger; app role INSERT limited to `(id, account_number, owner_user_id, currency, version, created_at, updated_at)`, UPDATE only `(status, updated_at, version)`; trigger `ledger_guard_account_integrity` (`LC008`).
- **Seed:** `SYS_FUNDING` (`SYS-FUNDING`), `SYS_PAYOUT` (`SYS-PAYOUT`), both `allow_negative = true` (D2).
- **Day 2 note:** the integrity trigger `ledger_guard_account_integrity` ships in V2 (not V3), because it protects the table V2 creates and the Day 2 grants rely on it. The balance guard (`LC006`) and balance trigger come with the journal in V3.
- **Java mapping:** `Account` maps `type`, `system_code`, `allow_negative`, `status`, `balance_paise` as `insertable = false` (and all but `status`, `updated_at`, `version` as `updatable = false`), so Hibernate's SQL matches the grants exactly. `version` is a JPA `@Version` (optimistic locking on status changes).
- **Tests:** `AccountDatabaseRulesIT` (raw SQL as `ledgercore_app`: `42501` on balance update / protected-column insert / DELETE / TRUNCATE / ADMIN insert; `LC008` for ADMIN, disabled or unknown owner and for a SYSTEM status change).

### `transactions` (Day 3, V3) — append-only — implemented
- **Why:** one row per posted money movement.
- **Constraints:** `status = 'POSTED'` only (rejections live in `audit_logs`); `amount_paise > 0`; source ≠ destination; `(type = 'REVERSAL') = (reverses_transaction_id IS NOT NULL)`; `UNIQUE reverses_transaction_id` (D6); `UNIQUE (initiated_by_user_id, idempotency_key)` (D17); `posting_txid` forced to `txid_current()`.
- **Indexes:** `(source_account_id, created_at DESC)`, `(destination_account_id, created_at DESC)`, `(created_at)`, `(initiated_by_user_id, created_at DESC)`.
- **Trigger** `ledger_validate_transaction` (`LC004`, `LC009`): per-type account rules, initiator role/ownership, currency, ACTIVE status, reversal mirror.

### `journal_entries` (Day 3, V3) — append-only — implemented
- **Why:** the double-entry legs; the authoritative record of every balance.
- **Constraints:** `direction IN (DEBIT, CREDIT)`, `amount_paise > 0`, `UNIQUE (transaction_id, direction)` (so at most 2 legs).
- **Index:** `(account_id, created_at)`; the UNIQUE index also serves `transaction_id` lookups.
- **Triggers:** leg validation (`LC002`, `LC005`), balance projection update, deferred "exactly 2 balanced legs at COMMIT" (`LC001`), no UPDATE/DELETE/TRUNCATE (`LC003`).

### `idempotency_records` (Day 5, V5)
- **Why:** duplicate-request protection, enforced by the database (D17).
- **Constraints:** `UNIQUE (user_id, idempotency_key)`; `UNIQUE transaction_id`; completed records need a response; a transaction id only with a 2xx response; deferred trigger: must be COMPLETED at COMMIT (`LC007`); COMPLETED rows immutable; never deleted.

### `audit_logs` (Day 3, V4) — append-only — implemented
- **Why:** who did what and when, including rejected and failed attempts (D9).
- **Constraint:** `action CHECK IN` the 8 standard actions (`TRANSACTION_POSTED`, `TRANSACTION_REJECTED`, `TRANSACTION_FAILED`, `ACCOUNT_STATUS_CHANGED`, `BALANCE_CHECK_RUN`, `RECONCILIATION_UPLOADED`, `RISK_EVENT_REVIEWED`, `ADMIN_BOOTSTRAPPED`).
- **Indexes:** `(actor_user_id, created_at DESC)`, `(action, created_at DESC)`, `(entity_type, entity_id)`.
- **Written by:** `AuditService.record` (inside the caller's transaction), `recordRejection` / `recordFailure` (own transaction, after a rollback), `AdminBootstrapper` (owner transaction). `actor_user_id` NULL = the system. `ip_address` is not filled in yet.

### `balance_check_runs` (Day 6, V6)
- **Why:** persisted consistency reports (D8): projection vs journal per account, global sum (must be 0), unbalanced transaction count.
- **Index:** `(started_at DESC)`.

### `reconciliation_batches` / `reconciliation_items` (Day 7, V7)
- **Why:** settlement file uploads and their per-line results.
- **Constraints:** `file_sha256 UNIQUE` (the same file is never processed twice); `UNIQUE (batch_id, line_number)`; partial unique indexes on `matched_transaction_id` and `external_id` `WHERE result = 'MATCHED'` (no double settlement across batches).

### `outbox_events` (Day 8, V8)
- **Why:** guarantees every committed posting or rejection reaches the risk engine, even after a crash (D10).
- **Constraints:** `UNIQUE (event_type, aggregate_id)`; partial index `(next_attempt_at) WHERE status = 'PENDING'`.

### `risk_events` (Day 8, V8)
- **Why:** explainable risk flags for admins. Mutable only in review columns.
- **Constraints:** `UNIQUE (source_outbox_event_id, rule_code)` (reprocessing can't duplicate a flag).
- **Indexes:** `(status, created_at DESC)`, `(user_id, created_at DESC)`, `(transaction_id)`.

### Evaluated and rejected
- `roles`, `user_roles` → `users.role` (D5).
- `reversals` → `transactions.reverses_transaction_id UNIQUE` (D6).

## How the ledger triggers work together (Day 3)

One posting by `LedgerPostingService` is one database transaction with three INSERTs. This is what fires, in order:

| Step | Statement | Trigger(s) | What it guarantees |
|---|---|---|---|
| 0 | `SELECT … FROM accounts WHERE id IN (src, dst) ORDER BY id FOR UPDATE` | — | both rows locked in id order; status and balance can't change under us (C5) |
| 1 | `INSERT INTO transactions` | `transactions_validate` (BEFORE, `ledger_validate_transaction`) | forces `posting_txid = txid_current()`; locks both accounts `FOR NO KEY UPDATE` (no-op on the app path); both ACTIVE (`LC009`); currency; per-type rules: DEPOSIT = SYS_FUNDING → customer by an ADMIN, TRANSFER = customer → customer by the source owner, WITHDRAWAL = customer → SYS_PAYOUT by the owner, REVERSAL = exact mirror of a non-reversal by an ADMIN (`LC004`) |
| 1b | | row CHECKs, `UNIQUE reverses_transaction_id`, `UNIQUE (initiated_by_user_id, idempotency_key)` | amount > 0, source ≠ destination, a reversal links its original, at most one reversal, one posting per key |
| 1c | | `transactions_have_balanced_entries` (deferred) | queued for COMMIT |
| 2 | `INSERT INTO journal_entries` (DEBIT) | `journal_entries_validate` (BEFORE, `ledger_validate_entry`) | same DB transaction as its parent (`LC002`); DEBIT on the source for exactly the amount (`LC005`) |
| 2b | | `UNIQUE (transaction_id, direction)` | at most one DEBIT and one CREDIT (`23505` for a third leg) |
| 2c | | `journal_entries_apply_balance` (AFTER, `SECURITY DEFINER`) | `balance_paise -= amount` on the source, **in the same statement**; `accounts_guard_balance` sees `pg_trigger_depth() = 2` and allows it; the balance CHECK (`23514`) still applies |
| 3 | `INSERT INTO journal_entries` (CREDIT) | as step 2 | CREDIT on the destination; `balance_paise += amount` |
| 4 | `COMMIT` | `journal_entries_balanced`, `transactions_have_balanced_entries` (deferred) | exactly 2 legs, debits = credits = amount, or the whole transaction rolls back (`LC001`) |

Outside a posting: a top-level `UPDATE accounts SET balance_paise …` hits `accounts_guard_balance` at depth 1 (`LC006`; the app role is stopped earlier by privileges, `42501`). UPDATE/DELETE/TRUNCATE on `transactions`, `journal_entries` and `audit_logs` hit `ledger_reject_modification` (`LC003`; again `42501` first for the app role).

**Why triggers and not Java only?** Java checks give clean error codes; the triggers make the rules hold for *every* writer: a bug, a forgotten code path, SQL injection, or a person with a SQL console. **Why deferred?** Legs arrive one row at a time, so the posting is briefly incomplete inside the transaction; the completeness check must run when all rows are present, at COMMIT.

**Only `LedgerPostingService` writes financial tables.** `LedgerRepository`'s insert and lock methods are package-private and called only by the posting service; `FinancialWritePathTest` scans the sources and fails if any other class contains SQL that writes `transactions`, `journal_entries` or `balance_paise`.

**Tests (all real PostgreSQL):** `LedgerDatabaseRulesIT` (Scenario D, empty/single-leg/late-appended postings, third leg, half amounts, unrelated account, swapped directions, every LC004 mapping, reversal mirror, `23514` overdraft, `42501`/`LC006` balance protection, global sum 0), `AppendOnlyIT` (Scenario E: `42501` for the app role, `LC003` for the owner), `AccountStatusDbIT` (`LC009` for every type on FROZEN/CLOSED, freeze-vs-posting in both orders), `GrantMatrixIT`, `AuditActionContractIT`, `LedgerPostingServiceIT`, `DepositIT`. The C6.3a account-integrity cases (`AccountIntegrityIT` in the plan) were already covered on Day 2 by `AccountDatabaseRulesIT`.

## Migration plan

| File | Day | Contents |
|---|---|---|
| `V1__create_users.sql` | 2 | users |
| `V2__create_accounts.sql` | 2 | accounts + seeded system accounts |
| `V3__create_ledger.sql` | 3 | transactions, journal_entries, all ledger triggers |
| `V4__create_audit_logs.sql` | 3 | audit_logs + immutability triggers |
| `V5__create_idempotency.sql` | 5 | idempotency_records + integrity triggers |
| `V6__create_balance_check_runs.sql` | 6 | balance_check_runs |
| `V7__create_reconciliation.sql` | 7 | reconciliation tables |
| `V8__create_risk_events.sql` | 8 | outbox_events, risk_events |

Every migration ends with explicit `GRANT ... TO ${appRole}`. **Never edit an applied migration**; add `V3_1__...` instead.

## Roles (implemented on Day 1)

| Role | Created by | Used by | Powers |
|---|---|---|---|
| `postgres` (image superuser) | postgres image | init script; tests that simulate corruption | everything |
| `ledgercore_owner` | `01-roles.sh` | Flyway; admin bootstrap (Day 2) | owns the database and schema objects; `NOSUPERUSER` |
| `ledgercore_app` | `01-roles.sh` | the running application | `USAGE` on `public`, no `CREATE`; per-table grants from each migration |

`01-roles.sh` runs only on an empty data volume. After changing it or the passwords, recreate the volume with `docker compose down -v` (**deletes local data**).

## Error codes raised by the database

Translated by `LedgerExceptionTranslator` after the transaction has ended. Codes that mean "the application has a bug" become `LedgerIntegrityException` → generic 500 `INTERNAL_ERROR` (full cause in the log only).

| SQLSTATE | Meaning | API result |
|---|---|---|
| LC001 | wrong number of legs or unbalanced at COMMIT | 500 |
| LC002 | leg added outside the creating DB transaction | 500 |
| LC003 | UPDATE/DELETE/TRUNCATE on an append-only table | 500 |
| LC004 | transaction breaks the type rules | 422 `LEDGER_RULE_VIOLATION` |
| LC005 | leg doesn't match its transaction | 500 |
| LC006 | direct change to `balance_paise` | 500 |
| LC007 | idempotency record committed while not COMPLETED | 500 |
| LC008 | account integrity (SYSTEM account / owner rules) | 500 (the service checks first: 422 `SYSTEM_ACCOUNT_IMMUTABLE` / `USER_NOT_ELIGIBLE`) |
| LC009 | account not ACTIVE | 422 `ACCOUNT_NOT_ACTIVE` |
| 23505 on `reverses_transaction_id` | already reversed | 409 `ALREADY_REVERSED` |
| 23505 on `transactions_idempotency_key_uq` | second posting with the same `Idempotency-Key` | 409 `DUPLICATE_POSTING` (Day 3–4; Day 5 replays instead) |
| 23514 on balance CHECK | overdraft past the app check | 422 `INSUFFICIENT_FUNDS` |

**Known limitation:** a superuser can disable triggers (`session_replication_role = replica`) and bypass every rule. The app never connects as a superuser, and the Day 6 balance check detects the drift.
