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

### D18 — Account status lifecycle (Day 2)
- **Decision:** `ACTIVE ⇄ FROZEN`, and `ACTIVE/FROZEN → CLOSED`. CLOSED is final (422 `ACCOUNT_CLOSED`), and only a zero-balance account can be closed (422 `ACCOUNT_BALANCE_NOT_ZERO`). Setting the current status again is a no-op. SYSTEM accounts can't change status (422 `SYSTEM_ACCOUNT_IMMUTABLE`, and `LC008` in the database).
- **Why:** the plan lists the three statuses but not the transitions. Closing an account with money in it would strand funds that only a migration could move; reopening a closed account breaks the meaning of "closed" in banking.
- **Trade-off:** a mistaken close can't be undone through the API. Acceptable for v1; a support process would open a new account.

## Day 4 implementation decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-17 | `PostingWorkflow` holds the two shared halves of C9 (`postAndAudit` inside the transaction, `afterFailure` after it); `PostingResult` replaces `DepositResult` | Deposits, transfers and withdrawals (and reversals on Day 6) audit and translate errors identically; one implementation, one set of tests. |
| 2026-12-17 | One `TransferFacade` with `transfer()` and `withdraw()`, calling two separate `@Transactional` services | The plan names `TransferFacade` and puts the Day 5 retry loop there; a withdrawal is a transfer to `SYS_PAYOUT`, so one facade keeps the retry in one place. The services are separate beans so every call goes through a proxy. |
| 2026-12-17 | Source not owned → 404, **not** audited (the plan's Day 4 task list calls "not the owner" a thrown rejection) | C9 says `ResourceNotFoundException` isn't audited, and D11 says not-yours must look exactly like doesn't-exist. Business-rule 422s (same account, over the limit, system destination) are audited. |
| 2026-12-17 | `POST /transfers` and `/withdrawals` require ROLE_USER | Admins have no customer accounts (D5, `LC008`); a 403 is clearer than a 404 from the ownership check. |
| 2026-12-17 | Destination by id **or** account number, exactly one (`@AssertTrue`) → 400 otherwise | C8 allows either; accepting both would make it ambiguous which one wins. |
| 2026-12-17 | `GET /admin/transactions` implemented on Day 4 | API table lists it for Day 4; same JDBC read model, filters cast in SQL so NULL means "any". |
| 2026-12-17 | Account history is read from `journal_entries` joined to `transactions` | One row per leg on that account gives the account's own direction for free and uses the `(account_id, created_at)` index. |
| 2026-12-17 | `AuditOnRollbackIT` injects the failure by making the `TRANSACTION_POSTED` audit write throw (`@MockitoSpyBean`) | It runs after both legs and the balance updates, inside the same transaction: the latest possible point before COMMIT. No test-only hook in production code. |

## Day 3 implementation decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-16 | Ledger read models are JDBC records (`TransactionView`, `JournalEntryView`), not JPA `@Immutable` entities | One persistence style for the ledger (`JdbcClient`), no Hibernate session holding ledger rows, and `ddl-auto: validate` stays limited to `users`/`accounts`. The plan allowed either. |
| 2026-12-16 | References are `TXN-yyyyMMdd-` + **10** Crockford base-32 characters (the plan's example has 6) | 50 random bits per day: a collision, which would abort the posting on the UNIQUE constraint, is practically impossible. Still well under `VARCHAR(40)`. |
| 2026-12-16 | A second deposit with the same `Idempotency-Key` → 409 `DUPLICATE_POSTING` | The plan only says the UNIQUE constraint prevents a duplicate posting on Day 3. Day 5 adds `idempotency_records` and replays the original response instead; the constraint stays as the final guard. |
| 2026-12-16 | `GET /transactions/{id}` implemented on Day 3 (API table said Day 4) | The Day 3 test "journal entries visible via `GET /transactions/{id}`" needs it. Party check: the caller owns the source or destination account; otherwise 404 (D11). |
| 2026-12-16 | `AuditService.record` is `MANDATORY` (the plan says "joins the caller's transaction") | Stricter: calling it without a transaction fails instead of auto-committing an audit row on its own. `recordRejection` / `recordFailure` throw if a transaction is still active, which enforces "called only after the main transaction has ended". |
| 2026-12-16 | `DepositService` runs its transaction through a `TransactionTemplate` and does translation + post-rollback auditing in the same method | The C9 shape without a separate facade class: the catch block is guaranteed to run after the transaction has ended. Day 4's `TransferFacade` adds the retry loop around the same idea. |
| 2026-12-16 | LC001–LC003, LC005–LC008 → `LedgerIntegrityException` → generic 500 | They mean the application has a bug; the client gets `INTERNAL_ERROR` and a `traceId`, the log gets the cause. |
| 2026-12-16 | Deposit body takes `accountId` (UUID) only | Admin tools list accounts with their ids (`GET /admin/accounts`); account-number lookup arrives with transfers on Day 4. |
| 2026-12-16 | `GlobalExceptionHandler` adds `code`/`traceId` in `createResponseEntity`, and maps `HandlerMethodValidationException` to `VALIDATION_FAILED` | Spring passes a null body to `handleExceptionInternal` for method-parameter validation (e.g. `@Pattern` on the `Idempotency-Key` header), so the Day 1 hook missed those responses. Found by `DepositIT`. |

## Day 2 implementation decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-15 | Account integrity trigger (C6.3a, `LC008`) is in **V2**, not V3 | It guards the `accounts` table that V2 creates, and the Day 2 column grants assume it. V3 stays about the ledger. |
| 2026-12-15 | `LEDGERCORE_JWT_SECRET` must be **Base64** and decode to ≥ 32 bytes | One unambiguous format (`openssl rand -base64 32`). A raw-text fallback would hide weak secrets; the placeholder in `.env.example` is rejected at startup. |
| 2026-12-15 | BCrypt work factor 12 (`ledgercore.security.bcrypt-strength`), 4 in tests | 12 ≈ a few hundred ms per hash on a laptop: slow for attackers, fine for login. Tests only need correctness. |
| 2026-12-15 | Passwords: 10–72 characters **and** ≤ 72 bytes in UTF-8 | BCrypt ignores bytes after 72; Spring Security 6.3+ rejects longer inputs. |
| 2026-12-15 | Login for an unknown email still runs a BCrypt comparison (against a dummy hash) | Same response **and** similar timing for unknown email, wrong password and disabled user: no user enumeration by timing. |
| 2026-12-15 | The JWT decoder accepts only HS256, requires `iss=ledgercore`, `sub` and `role` | Blocks `alg: none` and algorithm-switching tokens; a token without a role can't be authorised. |
| 2026-12-15 | URL rules: `/api/v1/admin/**` → ADMIN; `/api/v1/accounts/**` → USER; other `/api/v1/**` → authenticated; `/actuator/**` except health → ADMIN; everything else denied | Coarse role checks at the edge; ownership in `AccountAccessService`. Admins have no customer accounts (the DB trigger agrees). Actuator access is revisited on Day 10. |
| 2026-12-15 | 401/403 from the filter chain are written as ProblemDetail by `ProblemDetailSecurityHandler` | Security errors happen before any controller, so `GlobalExceptionHandler` can't format them. |
| 2026-12-15 | Admin bootstrap takes a PostgreSQL advisory lock and refuses an email already used by a regular user | Two instances starting together can't create two admins; promoting an existing user silently would be surprising. |
| 2026-12-15 | Account creation retries a number collision in a **new** transaction (up to 5 times) | After a unique violation PostgreSQL aborts the transaction, so a retry inside it can't work. |
| 2026-12-15 | Controllers rely on Spring MVC's built-in method validation (no class-level `@Validated`) | `@Validated` switches to AOP validation, whose `ConstraintViolationException` became a 500; the built-in path returns 400. Found by `AccountIT.malformedIdOrPagingReturns400`. |
| 2026-12-15 | Lists return a `PageResponse` record, not Spring's `Page` | Stable JSON shape; `PageImpl`'s serialised form is an implementation detail. Sort order is fixed (newest first) so clients can't sort on arbitrary properties. |

## Day 1 implementation decisions

| Date | Decision | Reason |
|---|---|---|
| 2026-12-14 | Spring Boot **4.2.0** (latest stable on start.spring.io), springdoc-openapi **3.3.0**, Testcontainers **2.0.5** (managed by Boot) | Plan B3: latest stable compatible with Java 21. Compatibility proved by `./mvnw verify` and by the app serving `/swagger-ui.html`. |
| 2026-12-14 | Compile with `release 21`; the dev machine runs JDK 25 | Java 21 is the project's target language level. Building with a newer JDK and `--release 21` rejects any API newer than Java 21. CI (Day 10) will use JDK 21. |
| 2026-12-14 | No Day 1 migration (`V0_1__enable_extensions.sql` not needed) | `gen_random_uuid()` is built into PostgreSQL 13+. Flyway is configured and runs on every start. |
| 2026-12-14 | Local profile imports the repo-root `.env` (`spring.config.import: optional:file:../.env[.properties]`) | One file of local secrets for both Docker Compose and the app; it stays gitignored. |
| 2026-12-14 | Redis health indicator disabled in tests only | Redis gets its own Testcontainer on Day 8; locally, `/actuator/health` includes Redis and reports it UP. |
