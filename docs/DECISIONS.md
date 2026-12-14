# LedgerCore — Design Decisions

**Status:** D1–D17 approved by the team, unchanged from master plan Part C2, on **2026-12-14** (Day 1).
Later days must stay consistent with these decisions. Changing one needs a new entry here (never a silent edit) and a note in `PROGRESS.md`.

Each entry: the decision, why, the trade-off we accept, and what was rejected.

---

### D1 — UUID primary keys + human-readable transaction references
- **Decision:** every PK is `UUID DEFAULT gen_random_uuid()`. Transactions also get a unique `reference` such as `TXN-20261213-AB12CD`.
- **Why:** UUIDs are safe to expose in URLs (no enumeration of `/accounts/1`, `/accounts/2`). References are short, readable, and used for settlement matching (Day 7).
- **Trade-off:** 16-byte keys and random index inserts are a little slower than `BIGSERIAL`. Not significant at this scale.
- **Rejected:** sequential BIGINT ids (enumerable); ULID/UUIDv7 (not built into PostgreSQL 16).

### D2 — System accounts `SYS_FUNDING` and `SYS_PAYOUT`
- **Decision:** two SYSTEM accounts, seeded by Flyway on Day 2. Deposits debit `SYS_FUNDING`; withdrawals credit `SYS_PAYOUT`.
- **Why:** double-entry needs a contra account for every entry. Without them, money entering or leaving the platform can't balance. **This is an addition to the spec that the team must understand.**
- **Trade-off:** they become hot rows under load (see D7/C5, measured on Day 10).

### D3 — Sign convention
- **Decision:** each journal entry has a `direction` (`DEBIT`/`CREDIT`) and a positive `amount_paise`. For every account, `balance = SUM(credits) − SUM(debits)`. Customer accounts must stay ≥ 0; SYSTEM accounts may go negative (`allow_negative = true`).
- **Why:** one rule to explain. Because every transaction balances, **the sum of all balances is always exactly 0**: a single global integrity check.
- **Rejected:** signed amounts (easier to get the sign wrong; no explicit direction to validate).

### D4 — Money-movement types
| Type | Debit | Credit |
|---|---|---|
| DEPOSIT (admin) | SYS_FUNDING | customer |
| TRANSFER | source customer | destination customer |
| WITHDRAWAL | customer | SYS_PAYOUT |
| REVERSAL | original destination | original source |
- **Why:** covers every spec scenario with one posting engine and one rule: "DEBIT source, CREDIT destination".

### D5 — Role as a column (`users.role`)
- **Decision:** `role VARCHAR(10) CHECK (role IN ('USER','ADMIN'))` instead of `roles` + `user_roles` tables.
- **Why:** two fixed roles, one per user; the spec says to avoid unnecessary tables. Easy to migrate later if needed.

### D6 — No `reversals` table
- **Decision:** `transactions.reverses_transaction_id` is a nullable FK with a UNIQUE constraint.
- **Why:** the link lives on the reversal itself; UNIQUE makes a double reversal impossible, even with two admins clicking at once (second insert → `23505` → 409).

### D7 — Balance projection maintained by a database trigger
- **Decision:** `accounts.balance_paise` is updated only by an AFTER INSERT trigger on `journal_entries` (`SECURITY DEFINER`). The app role has no UPDATE on the column; a guard trigger rejects top-level balance updates; `CHECK (allow_negative OR balance_paise >= 0)` stays.
- **Why:** O(1) balance reads, a database-level overdraft guard, and the balance can only change together with a valid journal leg.
- **Trade-off / limit:** the guard (`pg_trigger_depth() >= 2`) proves only that the change ran inside *some* trigger. Against the app role the real control is privileges; the owner role is trusted (C6.3 protection boundary). The journal remains authoritative; the Day 6 balance check detects drift.
- **Rejected:** application-maintained balance (any code path or SQL injection could change it without a journal entry); computing every balance from the journal on read (slow, and no DB-level overdraft guard).

### D8 — `balance_check_runs` table
- **Decision:** persist every consistency-check report.
- **Why:** the spec requires reports, and the dashboard needs history.

### D9 — Failed attempts live in `audit_logs`
- **Decision:** rejections found *after* locking (insufficient funds, frozen) are **returned** as `PostingOutcome.Rejected`, not thrown, so the stored 422 idempotency response and the `TRANSACTION_REJECTED` audit row commit together. Rejections before posting (`TRANSACTION_REJECTED`) and unexpected failures (`TRANSACTION_FAILED`) are audited *after* the main transaction ends, via `TransactionTemplate` with `REQUIRES_NEW`.
- **Why:** a thrown exception would roll back the stored response; `@Transactional(REQUIRES_NEW)` breaks on self-invocation and would hold two pooled connections.
- **Only `TRANSACTION_REJECTED`** feeds the "repeated failures" risk rule.

### D10 — Risk engine flags, doesn't block; transactional outbox
- **Decision:** postings and rejections write an `outbox_events` row in the same DB transaction; a scheduled poller turns it into risk events.
- **Why:** a rule bug can never corrupt or slow down a posting, and a crash after commit can't lose an evaluation.
- **Trade-off:** events that exhaust retries become FAILED and need manual requeue.
- **Rejected:** `@TransactionalEventListener(AFTER_COMMIT)` (lost on crash); Kafka (unnecessary infrastructure).

### D11 — Another user's account → 404, not 403
- **Why:** 403 would confirm that the ID exists.

### D12 — JWT via Spring Security OAuth2 Resource Server (HS256)
- **Decision:** `NimbusJwtEncoder`/`NimbusJwtDecoder`, secret ≥ 256 bits from `LEDGERCORE_JWT_SECRET`, 15-minute default TTL (max 60). No refresh tokens or revocation in v1.
- **Why:** Spring's maintained JWT support instead of a hand-written filter.
- **Trade-off:** a disabled user's token stays valid until it expires (documented limitation).

### D13 — RFC 7807 `ProblemDetail` errors with a stable `code`
- **Implemented on Day 1:** `GlobalExceptionHandler` adds `code` and `traceId` to every error, plus `errors[]` for validation.

### D14 — READ COMMITTED + explicit `SELECT … FOR UPDATE`
- **Why:** pessimistic row locks give deterministic behaviour for balances. Lock all accounts in one statement ordered by `id` to prevent deadlocks.
- **Rejected for now:** SERIALIZABLE (also correct, but more serialization failures and retries). Taught on Day 4.

### D15 — Per-transaction maximum
- **Decision:** configurable max, default ₹10,00,000 = 100,000,000 paise. `Math.addExact`/`subtractExact` in Java.
- **Implemented on Day 1:** `Money.add/subtract/sum` use exact arithmetic and fail on overflow.

### D16 — Two database roles are mandatory
- **Decision:** `ledgercore_owner` owns the schema and runs Flyway; `ledgercore_app` runs the app with table- and column-level grants only (C6.6). Both are `NOSUPERUSER`.
- **Implemented on Day 1:** `docker/postgres-init/01-roles.sh`, two credential sets in `application.yml`, the same roles in Testcontainers, and `ApplicationContextIT` asserting `current_user = ledgercore_app`.
- **Why:** otherwise a bug or SQL injection runs with the owner's power and can UPDATE/DELETE history.

### D17 — Financial idempotency records are permanent
- **Decision:** never deleted. `transactions.idempotency_key` with `UNIQUE (initiated_by_user_id, idempotency_key)` is a second, permanent guard.
- **Why:** a retry hours or days later must replay the original result, never post again.
- **Trade-off:** the table grows forever (≈ 1 KB per money request); archiving would be a future manual process.

---

## Day 1 implementation decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-14 | Spring Boot **4.2.0** (latest stable on start.spring.io), springdoc-openapi **3.3.0**, Testcontainers **2.0.5** (managed by Boot) | Plan B3: latest stable compatible with Java 21. Compatibility proved by `./mvnw verify` and by the app serving `/swagger-ui.html`. |
| 2026-12-14 | Compile with `release 21`; the dev machine runs JDK 25 | Java 21 is the project's target language level. Building with a newer JDK and `--release 21` rejects any API newer than Java 21. CI (Day 10) will use JDK 21. |
| 2026-12-14 | No Day 1 migration (`V0_1__enable_extensions.sql` not needed) | `gen_random_uuid()` is built into PostgreSQL 13+. Flyway is configured and runs on every start. |
| 2026-12-14 | Local profile imports the repo-root `.env` (`spring.config.import: optional:file:../.env[.properties]`) | One file of local secrets for both Docker Compose and the app; it stays gitignored. |
| 2026-12-14 | Redis health indicator disabled in tests only | Redis gets its own Testcontainer on Day 8; locally, `/actuator/health` includes Redis and reports it UP. |
