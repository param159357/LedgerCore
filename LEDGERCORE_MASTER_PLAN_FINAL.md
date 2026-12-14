# LEDGERCORE — MASTER PLAN (10-DAY BUILD) — FINAL REVISION
## Double-Entry Payments Ledger & Risk Engine

> **Revision note:** this is the final revision of the master plan. Scope, stack, architecture, modules, APIs and the 10-day schedule are unchanged. Corrections from the enhanced revision are marked **🔧** in place, and corrections from the final review are marked **🔧F**. Part I is the enhanced-revision review; Part J is the final-review change log.

> **Keep this file in the project root.** It is the single source of truth for the project.
> To build, open your AI assistant in this folder and type a day prompt such as **`Make Day 1`**.
> The assistant must follow Part A (rules for the assistant) before doing anything.

---

# TABLE OF CONTENTS

- **PART A** — Instructions for the AI Assistant (read first, every day)
- **PART B** — Project Specification (what we are building)
- **PART C** — Baseline Technical Design (decisions every day must stay consistent with)
- **PART D** — The 10-Day Plan (detailed, day by day)
- **PART E** — Testing, Failure Scenarios and Performance
- **PART F** — Deployment, Documentation and DevOps
- **PART G** — Progress Tracking Template (`PROGRESS.md`)
- **PART H** — Copy-Paste Prompts
- **PART I** — 🔧 Technical Review: Problems, Corrections, Limitations, New Tests, Change Log
- **PART J** — 🔧F Final Review: Corrections and Change Log

---

# PART A — INSTRUCTIONS FOR THE AI ASSISTANT

You are helping a team of Java backend learners build **LedgerCore**, a serious placement portfolio project. When the user types **`Make Day N`** (or similar), follow this protocol exactly.

## A1. Day Protocol

1. **Read this whole file**, then read `PROGRESS.md` (create it from Part G if it does not exist).
2. **Check prerequisites.** If an earlier day is not marked complete in `PROGRESS.md`, stop and tell the user which acceptance criteria are still open. Ask whether to finish them first. Do not silently skip ahead.
3. **Start with a short teaching section.** Explain the day's concepts (listed under "Concepts to teach") in plain language before writing complex code.
4. **Implement only that day's scope.** Do not build future days' features. Do not pull in extra infrastructure.
5. **For every file**: give the complete file path and complete, runnable content. No `// ... rest of code` placeholders. Explain important annotations and design decisions.
6. **Write tests alongside the code**, not at the end.
7. **Run the build and tests** (`./mvnw verify` or the commands listed for the day). If you cannot run commands in your environment (for example no Docker available), say so clearly, give the exact commands, and ask the user to paste the output. **Never claim tests passed without seeing them pass.**
8. **Fix failures** before declaring the day complete.
9. **Check every acceptance criterion** for the day and report each as ✅ met or ❌ not met with evidence (test name, command output).
10. **Update `PROGRESS.md`**: completed features, pending items, known limitations, decisions made, and the actual test results.
11. **Update the docs** listed for the day under `docs/`.
12. **End the day** with: a summary, the suggested git commit message, 5 interview questions with short model answers about that day's work, and what Day N+1 will cover.

A "day" is a unit of scope, not a strict 24 hours. If a day's work needs several sessions, continue it with `Continue Day N`.

## A2. Behaviour Rules

1. Teach while implementing. Explain concepts before complex code.
2. One module at a time. No giant code dumps.
3. Give exact Maven, Docker, npm and git commands.
4. Never skip Flyway migrations. **Never edit a migration that has already been applied**; add a new `V{n}__...sql` instead.
5. Avoid unnecessary abstractions (no generic "BaseService<T>" hierarchies, no hexagonal ports for their own sake).
6. **Challenge technically incorrect decisions** from the user instead of agreeing blindly. Explain why.
7. Do not change the mandatory stack (Part B3) without a genuine technical reason **and** the user's approval.
8. Never fabricate benchmark numbers, test results or "it works" claims.
9. Never hardcode passwords, JWT secrets or database credentials. Use environment variables, with `.env.example` holding placeholders only.
10. Keep code readable: clear names, small methods, comments only where the "why" is not obvious.
11. Make sure the team can defend every line in a technical interview.
12. If something in Part C turns out to be wrong during implementation, stop, explain the problem, propose a fix and record the decision in `PROGRESS.md` and `docs/DECISIONS.md`.

## A3. Definition of Done (applies to every day)

A day is complete only when **all** of these hold:
- The code compiles and `./mvnw verify` passes (frontend days: `npm run build` and `npm test` pass).
- Every new financial or database rule is proven by an integration test against **real PostgreSQL via Testcontainers**, not Mockito.
- Flyway migrations apply cleanly on an empty database.
- The day's acceptance criteria are all met, with evidence.
- `PROGRESS.md` and the day's docs are updated.

---

# PART B — PROJECT SPECIFICATION

## B1. Problem Statement — Reliable Financial Transaction Processing

Payment applications face serious consistency problems under unreliable networks, server failures, retries and concurrent requests:

1. A server failure during a transfer can leave incomplete transaction records.
2. Repeated API requests can cause duplicate payments.
3. Concurrent withdrawals can result in overspending.
4. Internal transaction records may not match external settlement records.
5. Modifying historical transactions makes financial auditing unreliable.
6. Incorrect balance calculations can result in financial inconsistencies.
7. Suspicious transaction patterns may go undetected.

**Challenge:** design a backend that keeps financial correctness, prevents duplicate transactions and detects inconsistencies, even under failure.

## B2. Our Solution — LedgerCore

A double-entry payment ledger where every financial transaction is recorded accurately and consistently. **PostgreSQL is the source of truth** for financial records, with strong database-level guarantees, reliable transaction processing, auditing and reconciliation. An admin dashboard monitors accounts, transactions, risk events and reconciliation discrepancies.

| Problem | Our Solution |
|---|---|
| Incomplete transfers | Atomic PostgreSQL transactions |
| Duplicate payments | Idempotency keys and unique constraints |
| Concurrent withdrawals | PostgreSQL row-level locking |
| Financial record manipulation | Append-only journal and reversal entries |
| Incorrect balances | Double-entry accounting invariants |
| Settlement mismatches | Automated settlement reconciliation |
| Suspicious transactions | Velocity-based risk rules |
| Unauthorized access | JWT authentication and role-based access control |

This is **not** a CRUD app, tutorial project or simple wallet. It is an **educational portfolio prototype**, not a certified banking or payment-processing system. Never claim real banking integration, regulatory compliance or security certification.

## B3. Mandatory Technology Stack

| Area | Technology |
|---|---|
| Language | Java 21 LTS |
| Framework | Spring Boot (latest stable version compatible with Java 21 — check start.spring.io on Day 1 and pin the exact version in `pom.xml`) |
| Web / Persistence | Spring Web, Spring Data JPA, Hibernate |
| Security | Spring Security, JWT authentication, BCrypt |
| Build | Maven (with Maven Wrapper `./mvnw`) |
| Validation | Bean Validation (Jakarta Validation) |
| Database | PostgreSQL (16 or newer) |
| Migrations | Flyway |
| Cache / Rate limit | Redis — **caching and rate limiting only** |
| Testing | JUnit 5, Mockito, Spring Boot Test, Testcontainers, k6 |
| Infrastructure | Docker, Docker Compose, AWS EC2, GitHub Actions |
| Docs / Monitoring | Swagger / OpenAPI (springdoc), Spring Boot Actuator, Micrometer |
| Frontend | React + TypeScript (Vite), professional admin dashboard |

> Day 1 must confirm that the chosen Spring Boot version, springdoc-openapi version and Testcontainers version are compatible, and record them in `PROGRESS.md`.

## B4. Functional Requirements (Modules)

### Module 1 — Authentication and Authorization
User registration; login; BCrypt password hashing; JWT authentication and validation; USER and ADMIN roles; role-based access control; protected endpoints; account ownership validation; secure error handling (no stack traces, no user-enumeration hints). **Never trust user IDs supplied by the frontend** — the user identity always comes from the validated JWT.

### Module 2 — Account Management
Account creation, listing, details, status, ownership, currency, balance retrieval. **INR only** initially. Balances are derived from the ledger or from a transactionally maintained, verifiable balance projection.

### Module 3 — Double-Entry Accounting Ledger (most critical)
1. Every posted financial transaction generates debit and credit entries.
2. Total debits = total credits for every posted transaction.
3. Every journal entry references a valid transaction and account.
4. Posted journal entries are immutable.
5. Historical entries are never silently modified or deleted.
6. Corrections use reversal transactions.
7. All monetary calculations use exact arithmetic.

**Money storage rules:** BIGINT in PostgreSQL; INR in **paise**; Java `long` for bounded values; never `float`/`double`.

**Critical database invariant:** a normal CHECK constraint cannot validate debit = credit across multiple rows. We use a **deferred constraint trigger** (see C6). Application validation alone is not acceptable.

### Module 4 — Financial Transfer Engine
A transfer: (1) authenticates the user, (2) validates source and destination, (3) verifies ownership and permissions, (4) validates the amount, (5) verifies sufficient balance, (6) locks accounts, (7) creates the transaction record, (8) creates debit and credit entries, (9) validates invariants, (10) commits atomically.
Requirements: PostgreSQL transactions; `@Transactional` where appropriate; clear transaction boundaries; rollback on failure; consistent lock order; deadlock handling with safe retries; no partially committed transfers.

### Module 5 — Idempotency and Duplicate Prevention
Idempotency keys; database unique constraints; request-payload fingerprints; original response returned for repeated requests; **HTTP 409** when a key is reused with a different payload; safe handling of concurrent requests with the same key. **Enforced by PostgreSQL**, not only by application `if` checks.

### Module 6 — Concurrency Control
`SELECT ... FOR UPDATE` row locks; consistent lock order; appropriate isolation; deadlock handling; safe retries.
**Example:** account has ₹10,000; two simultaneous ₹7,000 withdrawals → exactly one succeeds; balance never negative. **Proved by Testcontainers integration tests.**

### Module 7 — Append-Only Financial Journal
Posted entries cannot be updated or deleted; corrections need reversal transactions that reference the original; creation timestamps; audit information; administrative actions recorded. Database-level protections.

### Module 8 — Account Balance Consistency
Recalculate balances from journal entries; compare with the stored projection; identify discrepancies; generate reports; update the projection atomically with postings. The journal stays authoritative.

### Module 9 — Settlement Reconciliation
CSV upload of simulated external settlement records; parsing and validation; matching against internal transactions; detection of missing, duplicate, amount-mismatched and unexpected records; reconciliation reports; persistent batches and discrepancy details. **Safe to retry.**

### Module 10 — Transaction Risk Engine
Simple, explainable, rule-based. Rules: many transactions in a short window; unusually frequent withdrawals; transactions over configurable thresholds; repeated failed attempts. Store triggered events with the reason; admins can inspect flags; thresholds configurable. **No machine learning.**

### Module 11 — Administrative Dashboard
React + TypeScript: overview, total accounts, total volume, account balances, transaction history, transaction details, debit/credit journal entries, transaction status, risk flags, reconciliation batches and discrepancies, balance consistency reports. Must show real backend data. No decorative animations.

## B5. Architecture Requirements
- **Modular monolith.** No microservices, no Kafka, no Kubernetes in the initial version.
- Separate controllers, services, repositories, entities, DTOs, security, exception handling, configuration and validation.
- Modules: `auth`, `user`, `account`, `transaction`, `ledger`, `idempotency`, `reconciliation`, `risk`, `audit`, `common`.
- PostgreSQL is the source of truth. Redis only caches and rate-limits, and never controls balances, financial locking, ledger correctness or idempotency correctness.
- Spring Data JPA for standard persistence; native SQL / JDBC (`JdbcClient`) for critical financial operations.
- Flyway for all migrations; `spring.jpa.hibernate.ddl-auto=validate` (never `update`/`create` outside throwaway experiments).
- Business logic stays out of controllers and repositories.

## B6. Non-Negotiable Engineering Rules
1. Never use floating-point types for money.
2. Never allow unbalanced posted transactions.
3. Never allow duplicate financial postings from repeated requests.
4. Never allow overspending through concurrent withdrawals.
5. Never allow partially committed transfers.
6. Never modify or delete posted journal entries.
7. Never bypass authentication or authorization.
8. Never trust unvalidated user input.
9. Never hardcode passwords, JWT secrets or database credentials.
10. Never rely on Redis for financial correctness.
11. Never claim a feature is complete without testing it.
12. Never fabricate benchmark results.
13. Never introduce unnecessary infrastructure.
14. Keep code readable and maintainable.

---

# PART C — BASELINE TECHNICAL DESIGN

> These are the **proposed** decisions. Day 1 presents them to the team for approval, explains the trade-offs, and records the final choices in `docs/DECISIONS.md`. Later days must stay consistent with what was approved.

## C1. Repository Layout

```
ledgercore/
├── LEDGERCORE_MASTER_PLAN.md        ← this file
├── PROGRESS.md                      ← progress record (Part G)
├── README.md
├── .env.example                     ← placeholders only, never real secrets
├── .gitignore                       ← includes .env
├── docker-compose.yml
├── docker/postgres-init/01-roles.sh   🔧 creates owner + app DB roles (C6.6)
├── .github/workflows/ci.yml
├── docs/
│   ├── ARCHITECTURE.md
│   ├── DECISIONS.md
│   ├── DATABASE.md
│   ├── API.md
│   ├── CONCURRENCY.md
│   ├── FAILURE_ANALYSIS.md
│   ├── TESTING.md
│   ├── BENCHMARKS.md
│   ├── DEPLOYMENT.md
│   └── INTERVIEW_NOTES.md
├── backend/
│   ├── pom.xml
│   ├── mvnw, mvnw.cmd, .mvn/
│   ├── Dockerfile
│   └── src/
│       ├── main/java/com/ledgercore/
│       │   ├── LedgerCoreApplication.java
│       │   ├── auth/            (controller, service, dto, security/)
│       │   ├── user/            (entity, repository, service)
│       │   ├── account/         (controller, service, repository, entity, dto)
│       │   ├── transaction/     (controller, service, dto — transfers, withdrawals, deposits, reversals)
│       │   ├── ledger/          (posting service, JDBC repository, journal entities, balance verification)
│       │   ├── idempotency/     (service, repository, entity)
│       │   ├── reconciliation/  (controller, service, csv parser, matcher, entities)
│       │   ├── risk/            (rules, engine, config properties, entities, controller)
│       │   ├── audit/           (service, entity, repository)
│       │   └── common/          (exceptions, error handler, money utils, config, validation, 🔧 outbox/)
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── application-local.yml
│       │   ├── redis/rate_limit.lua   🔧 (C13)
│       │   └── db/migration/    (V1__..., V2__..., ...)
│       └── test/java/com/ledgercore/
│           ├── support/         (IntegrationTestBase with Testcontainers, test data helpers)
│           └── ...              (tests mirror main packages)
├── frontend/                    (Vite + React + TypeScript)
└── load-tests/                  (k6 scripts + README)
```

Inside each module, use plain sub-packages only as needed: `controller`, `service`, `repository`, `entity`, `dto`.

## C2. Key Domain Decisions (to approve on Day 1)

| # | Decision | Reason |
|---|---|---|
| D1 | **Primary keys are UUIDs** (`gen_random_uuid()`), plus a human-readable unique `reference` on transactions (e.g. `TXN-20261213-AB12CD`). | Safe to expose in URLs, no enumeration of IDs; references are used for settlement matching. |
| D2 | **System accounts exist** alongside customer accounts. Seeded by Flyway: `SYS_FUNDING` (money entering the platform via admin deposits) and `SYS_PAYOUT` (money leaving via withdrawals). | Double-entry needs a contra account for every entry. Without system accounts, deposits and withdrawals cannot balance. **This is an addition to the spec the team must understand.** |
| D3 | **Sign convention:** each entry has `direction` (`DEBIT`/`CREDIT`) and a positive `amount_paise`. For every account, `balance = SUM(credits) − SUM(debits)`. Customer accounts must stay ≥ 0; system accounts may go negative (`allow_negative = true`). | One simple, explainable rule. Because every transaction balances, the sum of all account balances is always exactly 0 — a powerful global check. |
| D4 | **Money movement types:** `DEPOSIT` (admin funds a customer: debit SYS_FUNDING, credit customer), `TRANSFER` (debit source, credit destination), `WITHDRAWAL` (debit customer, credit SYS_PAYOUT), `REVERSAL` (mirror of the original's entries). | Covers the spec's transfer and withdrawal scenarios with one posting engine. |
| D5 | **Roles stored as `users.role` column** with `CHECK (role IN ('USER','ADMIN'))` instead of `roles` + `user_roles` tables. | Only two fixed roles and one role per user. The spec says "avoid unnecessary tables". Easy to migrate later if many-to-many roles become necessary. |
| D6 | **No separate `reversals` table.** `transactions.reverses_transaction_id` is a nullable FK with a **UNIQUE** constraint. | The reference lives on the reversal itself; UNIQUE stops a transaction being reversed twice. |
| D7 🔧 | **Balance projection** `accounts.balance_paise` is maintained **by a PostgreSQL trigger on `journal_entries` insert**, not by application code. The app DB role has no UPDATE privilege on the column, and a guard trigger rejects balance changes made by top-level statements (🔧F it can't prove which trigger made a change; see the protection boundary in C6.3). Still guarded by `CHECK (allow_negative OR balance_paise >= 0)`. The journal stays authoritative; Module 8 verifies the projection. | O(1) balance reads, a database-level overspending guard, and the projection can only change together with a valid posting (C6.3). |
| D8 | **One extra table, `balance_check_runs`**, stores consistency report results. | The spec requires reports; persisting them gives the dashboard history. |
| D9 🔧 | **Failed transfer attempts** are recorded in `audit_logs` (action `TRANSACTION_REJECTED`). Rejections found after locking (insufficient funds, frozen) are **returned as a result, not thrown**, so the main transaction commits the audit row together with the stored 422 idempotency response. 🔧F Rejections found before the posting are audited as `TRANSACTION_REJECTED`, and unexpected failures that roll back as `TRANSACTION_FAILED`. Both are written **after** the main transaction ends, by `AuditService.recordRejection` / `recordFailure` (`TransactionTemplate` with `REQUIRES_NEW`, C9). The "repeated failed attempts" risk rule counts `TRANSACTION_REJECTED` rows only. | Keeps the stored rejection from being rolled back, avoids the `@Transactional` self-invocation trap, and never holds two pooled connections per request. |
| D10 🔧 | **Risk engine flags, it does not block** (initial version). Postings and rejections write an `outbox_events` row **in the same DB transaction**; a scheduled poller in the same application turns it into risk events (C12). Replaces `@TransactionalEventListener(AFTER_COMMIT)`. | Explainable, can't corrupt postings, keeps the transfer path fast, and a crash after commit can no longer lose an evaluation. 🔧F Events that exhaust their retries become FAILED and aren't evaluated until an operator requeues them (C12). No Kafka: one PostgreSQL table. |
| D11 | **Accessing another user's account returns 404**, not 403. | Avoids revealing which account IDs exist. |
| D12 | **JWT via Spring Security OAuth2 Resource Server** with an HMAC (HS256) secret from an environment variable (min 256-bit), using `NimbusJwtEncoder`/`NimbusJwtDecoder`. Access tokens expire after 15 minutes by default (configurable, max 60) 🔧. No refresh tokens or revocation in v1 (documented limitation). | Uses Spring's maintained JWT support instead of hand-written filters. |
| D13 | **Errors use RFC 7807 `ProblemDetail`** with a stable `code` field (e.g. `INSUFFICIENT_FUNDS`, `IDEMPOTENCY_KEY_REUSED`). | Consistent, standard, frontend-friendly. |
| D14 | **Isolation level: READ COMMITTED + explicit `SELECT ... FOR UPDATE`.** | Pessimistic locking gives deterministic behaviour for balances. SERIALIZABLE would also be correct but causes more retries; this trade-off is taught on Day 4. |
| D15 | **Max amount per transaction** is configurable (default ₹10,00,000 = 100,000,000 paise). Use `Math.addExact`/`subtractExact` in Java. | Keeps `long` arithmetic bounded and overflow-safe. |
| D16 🔧 | **Two database roles are mandatory** (previously optional): `ledgercore_owner` owns the schema and runs Flyway; `ledgercore_app` runs the application with table- and column-level grants only (C6.6). | Otherwise any bug or SQL injection could UPDATE/DELETE history or balances with the owner's privileges. |
| D17 🔧 | **Financial idempotency records are permanent and never deleted.** `transactions` also stores `idempotency_key` with `UNIQUE (initiated_by_user_id, idempotency_key)`. | A retry hours or days later must replay the original result, never post again. |

## C3. Database Schema (target state after Day 8)

All money columns are `BIGINT` paise. All timestamps are `TIMESTAMPTZ` set to `now()`.

### users
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK, default `gen_random_uuid()` |
| email | VARCHAR(254) | NOT NULL; unique on `lower(email)` |
| password_hash | VARCHAR(100) | NOT NULL (BCrypt) |
| full_name | VARCHAR(120) | NOT NULL |
| role | VARCHAR(10) | NOT NULL, CHECK IN ('USER','ADMIN'), default 'USER' |
| enabled | BOOLEAN | NOT NULL default true |
| created_at | TIMESTAMPTZ | NOT NULL default now() |
**Why:** identity and authorization. **Index:** unique index on `lower(email)`.
🔧F **The app role can't INSERT `role` or `enabled`.** They take their defaults (`USER`, `true`), so the application can't create ADMIN users through SQL. Admins come only from the owner-credential bootstrap (C10).

### accounts
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK |
| account_number | VARCHAR(20) | NOT NULL UNIQUE (human-readable) |
| owner_user_id | UUID | FK → users(id); NULL only for SYSTEM accounts |
| type | VARCHAR(10) | NOT NULL CHECK IN ('CUSTOMER','SYSTEM'), 🔧F default 'CUSTOMER' |
| system_code | VARCHAR(30) | UNIQUE, NULL for customer accounts (e.g. 'SYS_FUNDING') |
| currency | CHAR(3) | NOT NULL CHECK (currency = 'INR') |
| status | VARCHAR(10) | NOT NULL CHECK IN ('ACTIVE','FROZEN','CLOSED'), 🔧F default 'ACTIVE' |
| balance_paise | BIGINT | NOT NULL default 0 |
| allow_negative | BOOLEAN | NOT NULL default false |
| version | BIGINT | NOT NULL default 0 |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |
**Business constraints:** `CHECK (allow_negative OR balance_paise >= 0)`; `CHECK ((type='CUSTOMER' AND owner_user_id IS NOT NULL AND system_code IS NULL) OR (type='SYSTEM' AND owner_user_id IS NULL AND system_code IS NOT NULL))`; `CHECK (type='SYSTEM' OR allow_negative = false)`.
**Indexes:** `(owner_user_id)` for "my accounts".
🔧 **Balance protection (added in V3):** `balance_paise` changes only through the journal trigger (C6.3), and inserts must start at 0. The app role has UPDATE only on `(status, updated_at, version)`. `version` is bumped by status changes only.
🔧F **Account integrity (C6.3a):** the app role can INSERT only `(id, account_number, owner_user_id, currency, version, created_at, updated_at)`. So every account it creates is a CUSTOMER account: ACTIVE, balance 0, `allow_negative = false`, no `system_code`. A trigger requires the owner to be an existing, enabled `USER`, and blocks SYSTEM-account creation and SYSTEM status changes by anyone except the table owner (migrations).

### transactions (append-only)
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK |
| reference | VARCHAR(40) | NOT NULL UNIQUE |
| type | VARCHAR(12) | NOT NULL CHECK IN ('DEPOSIT','TRANSFER','WITHDRAWAL','REVERSAL') |
| status | VARCHAR(10) | NOT NULL CHECK (status = 'POSTED') — only posted transactions are stored; rejections live in audit_logs |
| amount_paise | BIGINT | NOT NULL CHECK (amount_paise > 0) |
| currency | CHAR(3) | NOT NULL CHECK (currency='INR') |
| source_account_id | UUID | FK → accounts, NOT NULL |
| destination_account_id | UUID | FK → accounts, NOT NULL, CHECK (source ≠ destination) |
| initiated_by_user_id | UUID | FK → users, NOT NULL |
| reverses_transaction_id | UUID | FK → transactions, UNIQUE, NULL unless REVERSAL; CHECK ((type='REVERSAL') = (reverses_transaction_id IS NOT NULL)) |
| description | VARCHAR(255) | NULL |
| idempotency_key 🔧 | VARCHAR(100) | NOT NULL; **UNIQUE (initiated_by_user_id, idempotency_key)**. A permanent duplicate guard on the financial table itself. |
| posting_txid | BIGINT | NOT NULL — forced to `txid_current()` by trigger |
| created_at | TIMESTAMPTZ | NOT NULL |
**Indexes:** `(source_account_id, created_at DESC)`, `(destination_account_id, created_at DESC)`, `(created_at)`, `(initiated_by_user_id, created_at DESC)` for risk rules.
🔧 **Semantic rules enforced in PostgreSQL (C6.1):** account types per transaction type, currency match, initiator ownership or role, and a reversal must exactly mirror a non-reversal original.

### journal_entries (append-only)
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK |
| transaction_id | UUID | NOT NULL FK → transactions |
| account_id | UUID | NOT NULL FK → accounts |
| direction | VARCHAR(6) | NOT NULL CHECK IN ('DEBIT','CREDIT') |
| amount_paise | BIGINT | NOT NULL CHECK (amount_paise > 0) |
| created_at | TIMESTAMPTZ | NOT NULL |
**Indexes:** `(transaction_id)`, `(account_id, created_at)`.
🔧 **Added:** `UNIQUE (transaction_id, direction)`, so a transaction has at most one DEBIT and one CREDIT leg. Each leg must match its parent exactly: DEBIT on `source_account_id`, CREDIT on `destination_account_id`, `amount_paise` equal to the transaction amount (C6.2). The UNIQUE index also serves `transaction_id` lookups, so the separate `(transaction_id)` index can be dropped.

### idempotency_records
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK |
| user_id | UUID | NOT NULL FK → users |
| idempotency_key | VARCHAR(100) | NOT NULL |
| operation | VARCHAR(30) | NOT NULL (e.g. 'TRANSFER', 'WITHDRAWAL') |
| request_hash | CHAR(64) | NOT NULL (SHA-256 hex) |
| status | VARCHAR(12) | NOT NULL CHECK IN ('IN_PROGRESS','COMPLETED') |
| response_status | INT | NULL until completed |
| response_body | JSONB | NULL until completed |
| transaction_id | UUID | FK → transactions, 🔧 **UNIQUE**, NULL if the request was rejected |
| created_at | TIMESTAMPTZ | NOT NULL |
| completed_at 🔧 | TIMESTAMPTZ | NULL until completed |
**Unique:** `(user_id, idempotency_key)` — **this is the database-level duplicate guard.**
🔧 **Removed:** `expires_at` and its cleanup index. Records are permanent (D17).
🔧 **Added:**
- `CHECK (status = 'IN_PROGRESS' OR (response_status IS NOT NULL AND response_body IS NOT NULL AND completed_at IS NOT NULL))`
- `CHECK (transaction_id IS NULL OR response_status BETWEEN 200 AND 299)`
- A deferred constraint trigger `idempotency_completed_at_commit`: a record must be `COMPLETED` at COMMIT, otherwise `LC007`.
- A BEFORE UPDATE trigger: a record whose `OLD.status = 'COMPLETED'` can't change.
- BEFORE DELETE and TRUNCATE triggers: always rejected.
- The app role has no DELETE grant.

### audit_logs (append-only)
id UUID PK; actor_user_id UUID FK NULL (NULL = system); action VARCHAR(50) NOT NULL 🔧F `CHECK (action IN (...))` with exactly the values below; entity_type VARCHAR(40); entity_id UUID; details JSONB; ip_address VARCHAR(45); created_at.

🔧F **Standard audit actions.** The Java `AuditAction` enum has exactly these values. `AuditService` accepts only the enum, and `AuditActionContractIT` asserts that the enum matches the database CHECK.

| Action | Written by | When | Transaction |
|---|---|---|---|
| `TRANSACTION_POSTED` | Transfer, Withdrawal, Deposit, Reversal services | posting committed; details: type, reference, amount (plus reason for reversals) | the posting transaction |
| `TRANSACTION_REJECTED` | the service (rejections found after locking) or `AuditService.recordRejection` (rejections found before the posting) | business-rule 422 on any money-moving request; details: operation, code | posting transaction / new transaction after rollback |
| `TRANSACTION_FAILED` | `AuditService.recordFailure` | unexpected error (DB error, lock timeout, bug) after rollback; details: operation, exception class, no stack trace | new transaction |
| `ACCOUNT_STATUS_CHANGED` | `AccountService` | admin status change; details: from, to | same transaction |
| `BALANCE_CHECK_RUN` | `BalanceVerificationService` | every run (actor NULL when scheduled) | the run-save transaction |
| `RECONCILIATION_UPLOADED` | `ReconciliationService` | batch completed | the batch transaction |
| `RISK_EVENT_REVIEWED` | `RiskEventService` | admin review | same transaction |
| `ADMIN_BOOTSTRAPPED` | `AdminBootstrapRunner` | bootstrap admin created | owner-credential transaction |

Only `TRANSACTION_REJECTED` feeds the `REPEATED_FAILURES` risk rule. `TRANSACTION_FAILED` reflects system errors, not user behaviour.
**Indexes:** `(actor_user_id, created_at DESC)`, `(action, created_at DESC)`, `(entity_type, entity_id)`.

### balance_check_runs
id UUID PK; triggered_by_user_id UUID FK NULL; started_at, finished_at TIMESTAMPTZ; accounts_checked INT; discrepancy_count INT; global_sum_paise BIGINT (must be 0); unbalanced_transaction_count INT; discrepancies JSONB (list of {accountId, projected, computed, difference}); status CHECK IN ('RUNNING','COMPLETED','FAILED').
**Index:** `(started_at DESC)`.

### reconciliation_batches
id UUID PK; file_name VARCHAR(255) NOT NULL; file_sha256 CHAR(64) NOT NULL **UNIQUE** (retry safety: the same file is never processed twice); period_start, period_end TIMESTAMPTZ NOT NULL; status CHECK IN ('PROCESSING','COMPLETED','FAILED'); total_records, matched_count, missing_count, duplicate_count, mismatch_count, unexpected_count, invalid_count INT; uploaded_by_user_id UUID FK NOT NULL; created_at, completed_at.
**Index:** `(created_at DESC)`.

### reconciliation_items
id UUID PK; batch_id UUID NOT NULL FK; line_number INT NULL (NULL for MISSING items, which come from the internal side); external_id VARCHAR(64); transaction_reference VARCHAR(40); external_amount_paise BIGINT NULL; internal_amount_paise BIGINT NULL; matched_transaction_id UUID FK NULL; result CHECK IN ('MATCHED','MISSING','DUPLICATE','AMOUNT_MISMATCH','UNEXPECTED','INVALID'); details VARCHAR(500).
**Unique:** `(batch_id, line_number)`. **Indexes:** `(batch_id, result)`, `(transaction_reference)`.
🔧 **Added (cross-batch duplicate protection):**
- Partial unique index on `(matched_transaction_id) WHERE result = 'MATCHED'`: a transaction is settled at most once, across all batches.
- Partial unique index on `(external_id) WHERE result = 'MATCHED'`: an external record is used at most once.
- Index on `(matched_transaction_id)`.
- Append-only for the app role (SELECT, INSERT).

### risk_events
id UUID PK; rule_code VARCHAR(40) NOT NULL; severity CHECK IN ('LOW','MEDIUM','HIGH'); user_id UUID FK; account_id UUID FK NULL; transaction_id UUID FK NULL; reason VARCHAR(500) NOT NULL (human-readable explanation); details JSONB (observed values vs thresholds); status CHECK IN ('OPEN','REVIEWED','DISMISSED') default 'OPEN'; reviewed_by_user_id UUID FK NULL; reviewed_at TIMESTAMPTZ NULL; review_note VARCHAR(500); created_at.
**Indexes:** `(status, created_at DESC)`, `(user_id, created_at DESC)`, `(transaction_id)`.
`risk_events` is mutable only in its review columns — it is a case-management table, not financial history. Review actions are written to `audit_logs`.
🔧 **Added:** `source_outbox_event_id UUID NOT NULL` FK → outbox_events, and `UNIQUE (source_outbox_event_id, rule_code)`. Reprocessing the same outbox event can never create a duplicate risk event.

### outbox_events 🔧 (new, Day 8)
| Column | Type | Constraints |
|---|---|---|
| id | UUID | PK |
| event_type | VARCHAR(40) | NOT NULL CHECK IN ('TRANSACTION_POSTED','TRANSACTION_REJECTED') |
| aggregate_id | UUID | NOT NULL (transaction id, or the audit_logs id for a rejection) |
| payload | JSONB | NOT NULL (userId, accountIds, type, amountPaise, occurredAt) |
| status | VARCHAR(10) | NOT NULL CHECK IN ('PENDING','PROCESSED','FAILED') default 'PENDING' |
| attempts | INT | NOT NULL default 0, CHECK (attempts >= 0) |
| next_attempt_at | TIMESTAMPTZ | NOT NULL default now() |
| last_error | VARCHAR(1000) | NULL |
| created_at | TIMESTAMPTZ | NOT NULL |
| processed_at | TIMESTAMPTZ | NULL |
**Unique:** `(event_type, aggregate_id)`, one event per fact. **Index:** partial `(next_attempt_at) WHERE status = 'PENDING'`.
**Why:** every committed posting or rejection is guaranteed to reach the risk engine, even if the app crashes right after commit (C12).

### Evaluated and rejected tables
- `roles`, `user_roles` → replaced by `users.role` (D5).
- `reversals` → replaced by `transactions.reverses_transaction_id UNIQUE` (D6).

### Migration plan
| File | Day | Contents |
|---|---|---|
| `V1__create_users.sql` | 2 | users |
| `V2__create_accounts.sql` | 2 | accounts + seeded system accounts |
| `V3__create_ledger.sql` | 3 | transactions, journal_entries, posting triggers, immutability triggers, 🔧 semantic and leg triggers, balance trigger + guard on accounts |
| `V4__create_audit_logs.sql` | 3 | audit_logs + immutability triggers |
| `V5__create_idempotency.sql` | 5 | idempotency_records 🔧 (durable; completion, immutability and no-delete triggers) |
| `V6__create_balance_check_runs.sql` | 6 | balance_check_runs |
| `V7__create_reconciliation.sql` | 7 | reconciliation tables 🔧 + partial unique indexes |
| `V8__create_risk_events.sql` | 8 | 🔧 outbox_events, then risk_events (which references it) |

🔧 Every migration ends with explicit `GRANT`s to `${appRole}` (Flyway placeholder), per C6.6. If a migration was already applied before this revision, put the changes in a new migration (`V3_1__...`); never edit an applied one.

## C4. Posting Engine Design (Day 3–4)

One internal service, `LedgerPostingService`, is the **only** code allowed to write to `transactions`, `journal_entries` and `accounts.balance_paise`. It uses `JdbcClient` (native SQL) because explicit control over locking and statements matters here.

```
PostingOutcome post(PostingRequest req)   // must be called inside an existing @Transactional
  // 🔧 PostingRequest = (type, sourceAccountId, destinationAccountId, amountPaise,
  //    initiatedBy, idempotencyKey, description, reversesTransactionId).
  //    Legs are DERIVED, never supplied: DEBIT source and CREDIT destination, both = amount.
  1. lock accounts:  SELECT ... FROM accounts WHERE id IN (:src, :dst) ORDER BY id FOR UPDATE
  2. validate statuses, currency, sufficient balance (customer accounts)
     → on failure RETURN PostingOutcome.Rejected(code)      // 🔧 no exception, no rollback
  3. INSERT INTO transactions (...)         // BEFORE trigger validates semantics (C6.1)
  4. INSERT INTO journal_entries (...)      // DEBIT, then CREDIT
                                            // BEFORE trigger validates each leg (C6.2)
                                            // AFTER trigger updates balance_paise (C6.3)
  5. RETURN PostingOutcome.Posted(transactionId, reference)
  (on COMMIT: deferred trigger verifies exactly 2 legs, debits = credits = amount)
  // 🔧 The original step "UPDATE accounts SET balance_paise ..." is removed:
  //    the app role is no longer allowed to run it.
```

### JPA vs native SQL vs JDBC (teach on Day 3)
| Option | Good for | Risk in financial paths |
|---|---|---|
| Spring Data JPA / Hibernate | CRUD for users, accounts metadata, admin queries | Hidden flush ordering, dirty-checking surprises, lazy loading, harder to see exact SQL and locks |
| JPA native queries / `@Lock(PESSIMISTIC_WRITE)` | Occasional locking queries | Still mixes the persistence context with manual SQL; stale entities possible |
| `JdbcClient` / JDBC | Posting, locking, balance updates, idempotency insert | More code, manual mapping — but every statement and lock is explicit and reviewable |

**Rule:** journal and transaction entities may be mapped in JPA as `@Immutable` read models for admin queries, but all writes go through `LedgerPostingService`.
🔧 In the `Account` JPA entity, `balance_paise` is mapped `insertable = false, updatable = false`, and every other column except `status`, `updated_at` and `version` is `updatable = false`. Hibernate then never generates SQL the app role isn't allowed to run.

## C5. Lock Ordering and Deadlocks (Day 4–5)
- Always lock all involved accounts in **one statement ordered by `id`**. Two transfers A→B and B→A then lock in the same order, so they cannot deadlock each other.
- The system accounts (SYS_FUNDING, SYS_PAYOUT) are locked too (their balance projection is updated). They can become hot rows under load; Day 10 load tests measure this and the docs discuss the trade-off.
- **Retries wrap the whole transaction**, never inside it. A non-transactional `TransferFacade` calls a `@Transactional` method and retries on SQLSTATE `40P01` (deadlock) or `40001` (serialization failure), max 3 attempts with exponential backoff + jitter. Because idempotency is in the same transaction, a retried attempt is safe.
- `spring.jpa.open-in-view=false`.
- 🔧 **Explicit locking must still include system accounts.** The balance trigger updates account rows in leg order (DEBIT, then CREDIT), which isn't id order. Step 1 already holds both row locks in id order, so the trigger's UPDATEs never wait and can't cause deadlocks. Never remove step 1.
- 🔧F The C6.1 trigger also takes `FOR NO KEY UPDATE` row locks on both accounts, in id order. On the application path these are no-ops, because `FOR UPDATE` is already held. They matter only for postings that bypass `LedgerPostingService`: they keep the account status unchanged until COMMIT.
- 🔧 **Lock wait cap:** HikariCP `connection-init-sql: SET lock_timeout = '5s'`. A timeout (`55P03`) is not retried in-process. It returns 503 `LOCK_TIMEOUT`, or 409 `IDEMPOTENCY_REQUEST_IN_PROGRESS` while waiting on the idempotency insert (C7). Clients retry safely with the same key.
- 🔧 **System-account contention (documented limitation):** every deposit locks `SYS_FUNDING` and every withdrawal locks `SYS_PAYOUT`, so these operations run one at a time on one row each. Correctness is unaffected; throughput is measured on Day 10. Possible later mitigations, not built: several funding/payout sub-accounts, or deriving system-account balances from the journal instead of a projection.

## C6. Database-Enforced Posting Invariant (Day 3) 🔧 Enhanced

The core of the project. **🔧 What was wrong:** the original trigger only checked "≥ 2 legs and debits = credits". That still accepts postings that balance but are wrong: a TRANSFER with three legs, a leg on an unrelated account, legs of 50 + 50 on a transaction of 100, swapped directions, a deposit from a customer account, or a "reversal" that doesn't mirror its original. The enhanced invariant keeps the existing accounting model (D3, D4) and adds one uniform rule that fits every supported type:

> **Every transaction has exactly two legs: one DEBIT of `amount_paise` on `source_account_id` and one CREDIT of `amount_paise` on `destination_account_id`.** Each type then restricts which accounts may be the source and the destination.

| Type | Source must be | Destination must be | Initiator / extra rules |
|---|---|---|---|
| DEPOSIT | system account `SYS_FUNDING` | a CUSTOMER account | an ADMIN |
| TRANSFER | a CUSTOMER account | a different CUSTOMER account | the source account's owner |
| WITHDRAWAL | a CUSTOMER account | system account `SYS_PAYOUT` | the source account's owner |
| REVERSAL | the original's destination | the original's source | an ADMIN; the original exists, is not a REVERSAL, same amount and currency; at most one reversal per original (`UNIQUE reverses_transaction_id`) |

Every original's legs are forced to be "DEBIT source / CREDIT destination". So swapping source and destination makes a reversal's legs the **exact inversion** of the original's legs, with no leg-by-leg comparison needed. This is easy to explain in an interview.

**Custom SQLSTATEs**, translated by `LedgerExceptionTranslator`:

| SQLSTATE | Meaning | API result |
|---|---|---|
| LC001 | wrong number of legs, or unbalanced, at COMMIT | 500 (a bug: the posting service never does this) |
| LC002 | leg added outside the DB transaction that created its transaction | 500 |
| LC003 | UPDATE/DELETE/TRUNCATE on an append-only table | 500 |
| LC004 | transaction breaks the type rules (accounts, initiator, reversal mirror, currency) | 🔧F 422 `LEDGER_RULE_VIOLATION`, logged at ERROR. Services check these rules first and return specific codes (e.g. `CANNOT_REVERSE_REVERSAL`); reaching the database rule means an application check is missing. |
| LC005 | leg doesn't match its transaction (account, direction or amount) | 500 |
| LC006 | direct change to `accounts.balance_paise` | 500 |
| LC007 | idempotency record committed while not COMPLETED (C7) | 500 |
| 🔧F LC008 | account integrity: SYSTEM account created or status-changed by a non-owner; customer account owner isn't an enabled USER | 500 (the services never do this) |
| 🔧F LC009 | source or destination account isn't ACTIVE | 422 `ACCOUNT_NOT_ACTIVE` (the service normally returns this itself after locking) |
| 23505 on `transactions_reverses_transaction_id_key` | already reversed | 409 `ALREADY_REVERSED` |
| 23514 on the balance CHECK | overdraft that slipped past the application check | 422 `INSUFFICIENT_FUNDS` |

### C6.1 Transaction semantics (BEFORE INSERT on `transactions`)

```sql
CREATE FUNCTION ledger_validate_transaction() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  src  accounts%ROWTYPE;
  dst  accounts%ROWTYPE;
  orig transactions%ROWTYPE;
  initiator_role TEXT;
BEGIN
  NEW.posting_txid := txid_current();          -- forced; the app cannot override it

  -- 🔧F Lock both accounts in id order. On the application path this is a no-op, because
  --     LedgerPostingService already holds FOR UPDATE. On any other path it keeps the status
  --     read below true until COMMIT: a concurrent freeze must wait for this transaction.
  PERFORM 1 FROM accounts
   WHERE id IN (NEW.source_account_id, NEW.destination_account_id)
   ORDER BY id
   FOR NO KEY UPDATE;

  SELECT * INTO src FROM accounts WHERE id = NEW.source_account_id;
  SELECT * INTO dst FROM accounts WHERE id = NEW.destination_account_id;
  SELECT role INTO initiator_role FROM users WHERE id = NEW.initiated_by_user_id;

  IF src.id IS NULL OR dst.id IS NULL OR initiator_role IS NULL THEN
    RAISE EXCEPTION 'Unknown account or initiator for %', NEW.reference USING ERRCODE = 'LC004';
  END IF;
  -- 🔧F Every posting type, REVERSAL included, needs both accounts ACTIVE (same rule as the app).
  IF src.status <> 'ACTIVE' OR dst.status <> 'ACTIVE' THEN
    RAISE EXCEPTION 'Account not ACTIVE for % (source %, destination %)',
      NEW.reference, src.status, dst.status USING ERRCODE = 'LC009';
  END IF;
  IF src.currency <> NEW.currency OR dst.currency <> NEW.currency THEN
    RAISE EXCEPTION 'Currency mismatch for %', NEW.reference USING ERRCODE = 'LC004';
  END IF;

  IF NEW.type = 'DEPOSIT' THEN
    IF src.system_code IS DISTINCT FROM 'SYS_FUNDING' OR dst.type <> 'CUSTOMER'
       OR initiator_role <> 'ADMIN' THEN
      RAISE EXCEPTION 'Invalid DEPOSIT %', NEW.reference USING ERRCODE = 'LC004';
    END IF;

  ELSIF NEW.type = 'TRANSFER' THEN
    IF src.type <> 'CUSTOMER' OR dst.type <> 'CUSTOMER'
       OR src.owner_user_id IS DISTINCT FROM NEW.initiated_by_user_id THEN
      RAISE EXCEPTION 'Invalid TRANSFER %', NEW.reference USING ERRCODE = 'LC004';
    END IF;

  ELSIF NEW.type = 'WITHDRAWAL' THEN
    IF src.type <> 'CUSTOMER' OR dst.system_code IS DISTINCT FROM 'SYS_PAYOUT'
       OR src.owner_user_id IS DISTINCT FROM NEW.initiated_by_user_id THEN
      RAISE EXCEPTION 'Invalid WITHDRAWAL %', NEW.reference USING ERRCODE = 'LC004';
    END IF;

  ELSIF NEW.type = 'REVERSAL' THEN
    SELECT * INTO orig FROM transactions WHERE id = NEW.reverses_transaction_id;
    IF initiator_role <> 'ADMIN'
       OR orig.id IS NULL
       OR orig.type = 'REVERSAL'                               -- no reversal of a reversal
       OR NEW.source_account_id      <> orig.destination_account_id
       OR NEW.destination_account_id <> orig.source_account_id
       OR NEW.amount_paise <> orig.amount_paise
       OR NEW.currency     <> orig.currency THEN
      RAISE EXCEPTION 'Invalid REVERSAL %', NEW.reference USING ERRCODE = 'LC004';
    END IF;
  END IF;

  RETURN NEW;
END $$;

CREATE TRIGGER transactions_validate
BEFORE INSERT ON transactions
FOR EACH ROW EXECUTE FUNCTION ledger_validate_transaction();
```

This replaces the original `ledger_set_posting_txid()` trigger, whose single job is now the first line. The existing row CHECKs stay: `amount_paise > 0`, `source ≠ destination`, `(type = 'REVERSAL') = (reverses_transaction_id IS NOT NULL)`, `status = 'POSTED'`, and `UNIQUE reverses_transaction_id`. If two admins reverse the same transaction at the same time, the second insert waits on the unique index and then fails with `23505`, which returns 409.

🔧F **Account status in the database.** `LedgerPostingService` still checks `status = 'ACTIVE'` after locking and returns `Rejected(ACCOUNT_NOT_ACTIVE)`, a clean, stored 422. The trigger repeats the same rule as a backstop (`LC009`), so a posting that bypasses or mis-implements the service still can't touch a FROZEN or CLOSED account. The rule applies to every type, including REVERSAL, exactly as the application rule does. To reverse a transaction on a frozen account, an admin reactivates the account first; both actions are audited. A status change made after the posting's locks are taken waits for the posting to commit, so a posting can never commit against an account that was frozen before its COMMIT became visible.

### C6.2 Leg validation (BEFORE INSERT on `journal_entries`)

```sql
-- in CREATE TABLE journal_entries:
CONSTRAINT journal_entries_one_leg_per_direction UNIQUE (transaction_id, direction)

CREATE FUNCTION ledger_validate_entry() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE t transactions%ROWTYPE;
BEGIN
  SELECT * INTO t FROM transactions WHERE id = NEW.transaction_id;
  IF t.id IS NULL OR t.posting_txid <> txid_current() THEN
    RAISE EXCEPTION 'Legs can only be added in the DB transaction that created %', NEW.transaction_id
      USING ERRCODE = 'LC002';
  END IF;
  IF NEW.amount_paise <> t.amount_paise
     OR (NEW.direction = 'DEBIT'  AND NEW.account_id <> t.source_account_id)
     OR (NEW.direction = 'CREDIT' AND NEW.account_id <> t.destination_account_id) THEN
    RAISE EXCEPTION 'Leg % % on % does not match transaction %',
      NEW.direction, NEW.amount_paise, NEW.account_id, t.reference USING ERRCODE = 'LC005';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER journal_entries_validate
BEFORE INSERT ON journal_entries
FOR EACH ROW EXECUTE FUNCTION ledger_validate_entry();
```

This replaces the original `ledger_assert_same_db_txn()`; the `posting_txid` check is kept inside it. The UNIQUE constraint allows at most one DEBIT and one CREDIT per transaction, so a third leg fails with `23505`.

### C6.3 Balance projection maintained by the database

**🔧 What was wrong:** the application updated `balance_paise` itself, so any code path or direct SQL with UPDATE rights could change a balance without a journal entry.

**Smallest reliable fix:** the application keeps its explicit locking and balance check (C4), but the projection is now written **only** by an AFTER INSERT trigger on `journal_entries`. Three things make it stick:

1. The app role has no UPDATE privilege on `balance_paise` (C6.6).
2. A guard trigger rejects any balance change made by a top-level statement. 🔧F It can't tell *which* trigger made a change; see the protection boundary below.
3. The existing `CHECK (allow_negative OR balance_paise >= 0)` still applies to the trigger's update.

```sql
CREATE FUNCTION ledger_apply_entry_to_balance() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, public AS $$
BEGIN
  UPDATE public.accounts
     SET balance_paise = balance_paise
                         + CASE WHEN NEW.direction = 'CREDIT' THEN NEW.amount_paise
                                ELSE -NEW.amount_paise END,   -- BIGINT overflow raises 22003
         updated_at    = now()
   WHERE id = NEW.account_id;
  RETURN NULL;
END $$;
-- Owned by ledgercore_owner (Flyway). SECURITY DEFINER lets it update the column the app role cannot.

CREATE TRIGGER journal_entries_apply_balance
AFTER INSERT ON journal_entries
FOR EACH ROW EXECUTE FUNCTION ledger_apply_entry_to_balance();

CREATE FUNCTION ledger_guard_balance_column() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' AND NEW.balance_paise <> 0 THEN
    RAISE EXCEPTION 'Accounts must be created with balance 0' USING ERRCODE = 'LC006';
  END IF;
  -- 🔧F pg_trigger_depth() = 1: this guard was fired by a top-level statement → reject.
  --     >= 2: the UPDATE was issued from inside SOME trigger function. PostgreSQL doesn't say
  --     which one; in this schema the only such function is ledger_apply_entry_to_balance.
  IF TG_OP = 'UPDATE' AND NEW.balance_paise IS DISTINCT FROM OLD.balance_paise
     AND pg_trigger_depth() < 2 THEN
    RAISE EXCEPTION 'balance_paise can only change through journal postings' USING ERRCODE = 'LC006';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER accounts_guard_balance
BEFORE INSERT OR UPDATE ON accounts
FOR EACH ROW EXECUTE FUNCTION ledger_guard_balance_column();
```

What this guarantees:
- The journal row and its balance change happen in **one statement**. If the trigger fails (CHECK, overflow), the leg insert fails too. A leg without its balance change, or the reverse, can't exist.
- 🔧F Who is stopped, and by what, is set out in the protection boundary below.
- The application check (after `FOR UPDATE`) gives a clean `Rejected(INSUFFICIENT_FUNDS)`. The CHECK is the backstop if that check is ever wrong.

🔧F **Protection boundary: what the guard does and doesn't prove.**
- `pg_trigger_depth() >= 2` proves only that the UPDATE ran inside *some* trigger function. It does **not** prove the change came from `ledger_apply_entry_to_balance`. It blocks direct statements; it isn't a proof of origin.
- **Against `ledgercore_app`, the real control is privileges.** The app role has no UPDATE on `balance_paise`, and no TRIGGER or CREATE privilege, so it can't define a trigger or function that would reach depth 2. Against this role the guard is defence in depth.
- **Against `ledgercore_owner`, the guard only catches mistakes** (a manual `UPDATE`, a careless migration). The owner owns the tables and functions. It can create its own trigger that updates balances, replace these functions, or run `ALTER TABLE ... DISABLE TRIGGER`. **The owner is a trusted role.** Its credentials are used only by Flyway and the admin bootstrap runner (C10), never by request-handling code.
- **A superuser can bypass everything** (e.g. `session_replication_role = replica`).
- **Detection, not prevention, for trusted roles:** the Day 6 balance check reports any drift between the projection and the journal, whoever caused it.

### C6.3a Account integrity 🔧F

**What was wrong:** the app role had full INSERT on `accounts`. A bug or SQL injection on that role could create a SYSTEM account (negative balances allowed), open a customer account for an admin or a disabled user, or freeze `SYS_FUNDING`.

**Fix:**
1. **Column-level INSERT grants** (C6.6) leave out `type`, `system_code`, `allow_negative`, `status` and `balance_paise`. Their defaults (`CUSTOMER`, NULL, `false`, `ACTIVE`, 0) always apply, and an INSERT naming any of them fails with `42501`.
2. **A trigger checks the rest:**

```sql
CREATE FUNCTION ledger_guard_account_integrity() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_is_table_owner BOOLEAN :=
    current_user = (SELECT pg_get_userbyid(relowner) FROM pg_class WHERE oid = TG_RELID);
  v_role TEXT; v_enabled BOOLEAN;
BEGIN
  IF TG_OP = 'INSERT' THEN
    IF NEW.type = 'SYSTEM' AND NOT v_is_table_owner THEN
      RAISE EXCEPTION 'SYSTEM accounts can only be created by migrations' USING ERRCODE = 'LC008';
    END IF;
    IF NEW.type = 'CUSTOMER' THEN
      SELECT role, enabled INTO v_role, v_enabled FROM users WHERE id = NEW.owner_user_id;
      IF v_role IS DISTINCT FROM 'USER' OR v_enabled IS NOT TRUE THEN
        RAISE EXCEPTION 'Customer account owner % must be an enabled USER', NEW.owner_user_id
          USING ERRCODE = 'LC008';
      END IF;
    END IF;
  ELSIF OLD.type = 'SYSTEM' AND NEW.status IS DISTINCT FROM OLD.status AND NOT v_is_table_owner THEN
    RAISE EXCEPTION 'Status of SYSTEM account % can only be changed by migrations', OLD.system_code
      USING ERRCODE = 'LC008';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER accounts_guard_integrity
BEFORE INSERT OR UPDATE ON accounts
FOR EACH ROW EXECUTE FUNCTION ledger_guard_account_integrity();
```

- The owner check compares `current_user` with the table's owner, so no role name is hard-coded. The SYSTEM accounts seeded in V2 are inserted by Flyway as the owner. The balance trigger runs as the owner (`SECURITY DEFINER`) and never changes `status`.
- **Java:** in `Account`, the fields `type`, `systemCode`, `allowNegative`, `status` and `balancePaise` are `insertable = false` and initialised in Java to the database defaults (`CUSTOMER`, null, false, `ACTIVE`, 0), so the in-memory entity matches the inserted row. `AccountService.changeStatus` rejects SYSTEM accounts with 422 `SYSTEM_ACCOUNT_IMMUTABLE` before the database would.

**Trust boundary (documented limitation):** the database can't know which end user made a request. Every identity column the app writes (`owner_user_id`, `initiated_by_user_id`) is asserted by the application from the validated JWT. The database checks that the claim is *structurally* valid:
- the account owner is an enabled USER;
- a transfer or withdrawal initiator owns the source account;
- deposits and reversals are initiated by an ADMIN, and the app role can't create ADMINs.

A misused app-role session could still open a zero-balance customer account for another existing user. Deciding *which* user is acting is the job of Module 1 (JWT plus ownership checks), and integration tests cover it. Also, the application process holds the owner password for Flyway, so code execution on the application host defeats every database-level control. Optional hardening, not required: run Flyway and the admin bootstrap as a separate deploy step and keep the owner password out of the runtime environment.

### C6.4 Completeness at COMMIT (deferred constraint triggers)

```sql
CREATE FUNCTION ledger_assert_balanced() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_txn UUID;
  v_amount BIGINT; v_debits NUMERIC; v_credits NUMERIC; v_legs INT;
BEGIN
  -- 🔧 IF, not CASE: PL/pgSQL would evaluate NEW.transaction_id on a transactions row → 42703
  IF TG_TABLE_NAME = 'transactions' THEN v_txn := NEW.id; ELSE v_txn := NEW.transaction_id; END IF;
  SELECT amount_paise INTO v_amount FROM transactions WHERE id = v_txn;
  SELECT COALESCE(SUM(amount_paise) FILTER (WHERE direction = 'DEBIT'), 0),
         COALESCE(SUM(amount_paise) FILTER (WHERE direction = 'CREDIT'), 0),
         COUNT(*)
    INTO v_debits, v_credits, v_legs
    FROM journal_entries WHERE transaction_id = v_txn;
  IF v_legs <> 2 OR v_debits <> v_amount OR v_credits <> v_amount THEN   -- 🔧 exactly 2, both = amount
    RAISE EXCEPTION 'Invalid posting %: legs=% debits=% credits=% amount=%',
      v_txn, v_legs, v_debits, v_credits, v_amount USING ERRCODE = 'LC001';
  END IF;
  RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER journal_entries_balanced
AFTER INSERT ON journal_entries
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION ledger_assert_balanced();

-- Fires for the transaction row too, so a POSTED transaction with zero legs can't commit.
CREATE CONSTRAINT TRIGGER transactions_have_balanced_entries
AFTER INSERT ON transactions
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION ledger_assert_balanced();
```

Because `status` can only be `'POSTED'`, is set at insert, and `transactions` is append-only, **a transaction can't exist as POSTED without exactly its two valid legs**. Every committed row has passed this check. The check runs three times per transaction (once for the transaction row, once per leg), which is negligible for two legs.

### C6.5 Append-only protection (unchanged)

```sql
CREATE FUNCTION ledger_reject_modification() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION '% on % is not allowed: table is append-only', TG_OP, TG_TABLE_NAME
    USING ERRCODE = 'LC003';
END $$;

CREATE TRIGGER journal_entries_no_update_delete BEFORE UPDATE OR DELETE ON journal_entries
  FOR EACH ROW EXECUTE FUNCTION ledger_reject_modification();
CREATE TRIGGER journal_entries_no_truncate BEFORE TRUNCATE ON journal_entries
  FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_modification();
-- Same three triggers for transactions (Day 3) and audit_logs (V4).
```

### C6.6 Database roles and grants 🔧 (now mandatory, set up on Day 1)

**🔧 What was wrong:** role separation was optional. Without it the application connects with owner or superuser rights, and every database protection above can be bypassed by a bug or by SQL injection.

**Roles:**
- `postgres`: the bootstrap superuser from the official image. Used only by the init script and by tests that deliberately simulate corruption.
- `ledgercore_owner`: owns the database and its objects, and runs Flyway. `NOSUPERUSER`.
- `ledgercore_app`: used by the running application. `NOSUPERUSER`, with only the grants below.

`docker/postgres-init/01-roles.sh` runs once, when an empty data volume is first started:

```bash
#!/bin/bash
# Runs once, on the first start of an EMPTY data volume (official postgres image entrypoint).
# Commit it with the executable bit (git update-index --chmod=+x ...) so the entrypoint
# executes it instead of sourcing it into its own shell.
set -euo pipefail
: "${LEDGERCORE_DB_OWNER_PASSWORD:?LEDGERCORE_DB_OWNER_PASSWORD must be set}"
: "${LEDGERCORE_DB_APP_PASSWORD:?LEDGERCORE_DB_APP_PASSWORD must be set}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     -v db_name="$POSTGRES_DB" \
     -v owner_role="${LEDGERCORE_DB_OWNER_USER:-ledgercore_owner}" \
     -v app_role="${LEDGERCORE_DB_APP_USER:-ledgercore_app}" \
     -v owner_pw="$LEDGERCORE_DB_OWNER_PASSWORD" \
     -v app_pw="$LEDGERCORE_DB_APP_PASSWORD" <<'SQL'
CREATE ROLE :"owner_role" LOGIN NOSUPERUSER NOCREATEROLE NOCREATEDB PASSWORD :'owner_pw';
CREATE ROLE :"app_role"   LOGIN NOSUPERUSER NOCREATEROLE NOCREATEDB PASSWORD :'app_pw';
ALTER DATABASE :"db_name" OWNER TO :"owner_role";
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO :"owner_role";   -- explicit; doesn't rely on PG15+ defaults
GRANT USAGE ON SCHEMA public TO :"app_role";              -- no CREATE for the app
SQL
```

🔧F **Notes on this script:**
- The original used psql's built-in `:"DBNAME"` variable. That works: psql sets `DBNAME` automatically on every connection, and this was tested. It's now passed explicitly as `db_name`, so the script doesn't depend on a psql built-in a reader may not know.
- Role names come from the same `LEDGERCORE_DB_OWNER_USER` / `LEDGERCORE_DB_APP_USER` variables that `application.yml` and the Flyway `appRole` placeholder use. Before this, they were hard-coded here but configurable everywhere else.
- `:'var'` interpolates a quoted literal and `:"var"` a quoted identifier. That works in the quoted heredoc (`<<'SQL'`), because psql does the interpolation, not bash.
- The script fails fast if either password is missing.

**`docker-compose.yml` postgres service.** The init script needs the passwords in the *postgres* container's environment:

```yaml
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: ${POSTGRES_DB}
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
      LEDGERCORE_DB_OWNER_USER: ${LEDGERCORE_DB_OWNER_USER}
      LEDGERCORE_DB_OWNER_PASSWORD: ${LEDGERCORE_DB_OWNER_PASSWORD}
      LEDGERCORE_DB_APP_USER: ${LEDGERCORE_DB_APP_USER}
      LEDGERCORE_DB_APP_PASSWORD: ${LEDGERCORE_DB_APP_PASSWORD}
    volumes:
      - pgdata:/var/lib/postgresql/data
      - ./docker/postgres-init:/docker-entrypoint-initdb.d:ro
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}"]
      interval: 5s
      retries: 10
```

The script runs only when the data volume is empty. After changing it or the role passwords locally, recreate the volume with `docker compose down -v`, which **deletes local data**.

**Two sets of credentials in `application.yml`:**

```yaml
spring:
  datasource:
    url: ${SPRING_DATASOURCE_URL}
    username: ${LEDGERCORE_DB_APP_USER:ledgercore_app}
    password: ${LEDGERCORE_DB_APP_PASSWORD}
    hikari:
      connection-init-sql: SET lock_timeout = '5s'      # see C5
  flyway:
    user: ${LEDGERCORE_DB_OWNER_USER:ledgercore_owner}
    password: ${LEDGERCORE_DB_OWNER_PASSWORD}
    placeholders:
      appRole: ${LEDGERCORE_DB_APP_USER:ledgercore_app}
```

**Grant matrix.** Each migration ends with the grants for its own tables, written with `${appRole}`. Example from the end of V3: `GRANT SELECT, INSERT ON transactions, journal_entries TO ${appRole};`

| Table | `ledgercore_app` privileges |
|---|---|
| users | SELECT; 🔧F INSERT (id, email, password_hash, full_name, created_at) only: **not** `role` or `enabled`; UPDATE (full_name, password_hash, enabled) |
| accounts | SELECT; 🔧F INSERT (id, account_number, owner_user_id, currency, version, created_at, updated_at) only: **not** `type`, `system_code`, `allow_negative`, `status` or `balance_paise`; UPDATE (status, updated_at, version). No DELETE. The UPDATE on at least one column is also what `SELECT ... FOR UPDATE` and the trigger's `FOR NO KEY UPDATE` need. |
| transactions, journal_entries, audit_logs | SELECT, INSERT only |
| idempotency_records | SELECT, INSERT, UPDATE (status, response_status, response_body, transaction_id, completed_at). No DELETE. |
| balance_check_runs, reconciliation_batches | SELECT, INSERT, UPDATE |
| reconciliation_items | SELECT, INSERT |
| risk_events | SELECT, INSERT, UPDATE (status, reviewed_by_user_id, reviewed_at, review_note) |
| outbox_events | SELECT, INSERT, UPDATE (status, attempts, next_attempt_at, last_error, processed_at) |
| flyway_schema_history | none |

The app role never gets TRUNCATE, TRIGGER, or CREATE on the schema.

🔧F **Exact grants for the two tables with column-level INSERT:**

```sql
-- end of V1__create_users.sql
GRANT SELECT ON users TO ${appRole};
GRANT INSERT (id, email, password_hash, full_name, created_at) ON users TO ${appRole};
GRANT UPDATE (full_name, password_hash, enabled) ON users TO ${appRole};

-- end of V2__create_accounts.sql (after seeding SYS_FUNDING and SYS_PAYOUT as the owner)
GRANT SELECT ON accounts TO ${appRole};
GRANT INSERT (id, account_number, owner_user_id, currency, version, created_at, updated_at)
  ON accounts TO ${appRole};
GRANT UPDATE (status, updated_at, version) ON accounts TO ${appRole};
```

Java mapping that matches these grants: in `User`, `role` and `enabled` are `insertable = false`, initialised to `USER` and `true`. For `Account`, see C6.3a.

**Testcontainers.** The singleton container runs the same init script. `@DynamicPropertySource` connects the application as `ledgercore_app` and Flyway as `ledgercore_owner`. `@ServiceConnection` is **not** used, because it would connect the application as the container's superuser and hide privilege bugs.

```java
static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
    .withEnv("LEDGERCORE_DB_OWNER_PASSWORD", "owner-test-pw")
    .withEnv("LEDGERCORE_DB_APP_PASSWORD", "app-test-pw")
    .withCopyFileToContainer(
        MountableFile.forHostPath("../docker/postgres-init/01-roles.sh", 0755),
        "/docker-entrypoint-initdb.d/01-roles.sh");

@DynamicPropertySource
static void db(DynamicPropertyRegistry r) {
  r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
  r.add("spring.datasource.username", () -> "ledgercore_app");
  r.add("spring.datasource.password", () -> "app-test-pw");
  r.add("spring.flyway.user", () -> "ledgercore_owner");
  r.add("spring.flyway.password", () -> "owner-test-pw");
}
```

The test support class also exposes two raw `DataSource`s. `appDataSource()` proves the app's own privileges can't break the rules. `superuserDataSource()` (`POSTGRES.getUsername()`) is used only to simulate corruption, via `SET session_replication_role = replica`, which disables ordinary triggers.

**Why deferred?** Rows are inserted one at a time. After the first leg the transaction is temporarily incomplete, which is fine *inside* the DB transaction. The completeness check must run when all legs are present, i.e. at COMMIT. If it fails, PostgreSQL rolls back the whole transaction.

**Known limitation (document it):** a database superuser can disable triggers and bypass every rule. Mitigations: the application never connects as a superuser, the owner role is `NOSUPERUSER`, and the balance check (Day 6) detects any drift such a bypass causes.

**Testing gotcha:** because ledger tables are append-only, tests **cannot** clean up with `DELETE`/`TRUNCATE`. Each test creates its own users and accounts (unique emails/IDs) and asserts only on its own data. One shared Testcontainers PostgreSQL per test run (singleton container pattern). 🔧 Tests that attack the database connect as `ledgercore_app`; tests that must simulate corruption use the superuser with `SET session_replication_role = replica` (C6.6).

## C7. Idempotency Design (Day 5)

Header: `Idempotency-Key` (required on POST transfers, withdrawals, deposits, reversals; 1–100 chars, `[A-Za-z0-9_-]`). Scope: `(user_id, idempotency_key)`.
Fingerprint: SHA-256 of `operation + canonical JSON of the validated request body` (sorted keys, normalised values).

🔧 **Service API:** `IdempotencyService.begin(userId, key, operation, hash)` returns `Started(recordId)`, `Replay(status, body)` or `Conflict`. `complete(recordId, status, body, transactionId)` fills in the result. Both use `JdbcClient` and `propagation = MANDATORY`, so they always run inside the posting transaction.

Flow, all inside the **same** DB transaction as the posting:
1. `INSERT INTO idempotency_records (...) VALUES (... 'IN_PROGRESS' ...) ON CONFLICT (user_id, idempotency_key) DO NOTHING RETURNING id`
2. **Row returned** → this is the first request. Run the posting (C9):
   - `Posted`: the `transactions` row also stores `idempotency_key`. `UNIQUE (initiated_by_user_id, idempotency_key)` is a second, permanent duplicate guard on the financial table itself. Complete the record with 201, the body and the transaction ID. Commit.
   - 🔧 `Rejected` (insufficient funds, frozen account): complete the record with the 422 body and no transaction, write the `TRANSACTION_REJECTED` audit row, and **return normally so the transaction commits**. Business rejections are results, not exceptions (C9).
3. **No row returned** → the key already exists. `SELECT` it.
   - `request_hash` differs → **409 `IDEMPOTENCY_KEY_REUSED`**. The hash includes the operation, so reusing a transfer key for a withdrawal is also a 409.
   - `COMPLETED` → return the stored status and body with the header `Idempotent-Replayed: true`. **No new posting.**
   - 🔧 A committed `IN_PROGRESS` row can't exist: a deferred constraint trigger raises `LC007` at COMMIT unless the record is `COMPLETED`.
4. **Concurrent duplicate:** if request #1 has inserted but not yet committed, request #2's `INSERT ... ON CONFLICT` **waits** on the unique index.
   - If #1 commits, #2 sees the conflict and replays.
   - If #1 rolls back, #2's insert succeeds and #2 becomes the first request.
   - Under READ COMMITTED, #2's follow-up `SELECT` sees #1's committed row.
   - 🔧 The wait is capped by `lock_timeout = 5s`. On timeout (`55P03`) #2 gets **409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`** with `Retry-After: 1`, and nothing is stored for #2.
5. **Validation errors** (400) and **auth/ownership errors** (401/403/404) are returned before step 1 and are not stored.
6. 🔧 **No expiry and no deletion.** The original 24-hour cleanup job is removed. Financial idempotency records are permanent (D17):
   - the app role has no DELETE privilege;
   - DELETE/TRUNCATE triggers reject the operation;
   - a COMPLETED record can't be updated.

   Storage is roughly 1 KB per money-moving request, which is acceptable for this project. Archiving would be a future, manual, documented process, and even then `transactions.idempotency_key` keeps the final guard.

🔧 **SQL for the record-integrity rules (end of V5):**

```sql
-- A record must be COMPLETED by the time its transaction commits.
CREATE FUNCTION idempotency_assert_completed() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM idempotency_records WHERE id = NEW.id AND status <> 'COMPLETED') THEN
    RAISE EXCEPTION 'Idempotency record % committed while not COMPLETED', NEW.id USING ERRCODE = 'LC007';
  END IF;
  RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER idempotency_completed_at_commit
AFTER INSERT ON idempotency_records
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION idempotency_assert_completed();

-- A COMPLETED record can never change (IN_PROGRESS → COMPLETED is the only allowed update).
CREATE FUNCTION idempotency_reject_completed_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = 'COMPLETED' THEN
    RAISE EXCEPTION 'Completed idempotency record % is immutable', OLD.id USING ERRCODE = 'LC003';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER idempotency_no_update_completed BEFORE UPDATE ON idempotency_records
  FOR EACH ROW EXECUTE FUNCTION idempotency_reject_completed_update();

-- Never deleted (reuses the C6.5 function).
CREATE TRIGGER idempotency_no_delete BEFORE DELETE ON idempotency_records
  FOR EACH ROW EXECUTE FUNCTION ledger_reject_modification();
CREATE TRIGGER idempotency_no_truncate BEFORE TRUNCATE ON idempotency_records
  FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_modification();

GRANT SELECT, INSERT ON idempotency_records TO ${appRole};
GRANT UPDATE (status, response_status, response_body, transaction_id, completed_at)
  ON idempotency_records TO ${appRole};
```

🔧 **Failure behaviour:**

| Situation | What happens | Result for the client |
|---|---|---|
| App crashes before COMMIT | PostgreSQL rolls back the record and the posting together | Retry runs as a fresh request; correct, because nothing happened |
| App crashes after COMMIT, before the response; or the HTTP request times out | Record is COMPLETED | Retry replays the original 201 with the same transaction ID |
| Retry 25 hours, or 30 days, later | Record still exists | Original result replayed |
| Record missing anyway (e.g. a superuser deleted it) | Insert into `transactions` hits `UNIQUE (initiated_by_user_id, idempotency_key)` | 409; still only one posting |
| Same key, different payload | Hash mismatch | 409 `IDEMPOTENCY_KEY_REUSED` |
| Database error mid-posting (e.g. the `23514` backstop) | The DB transaction is aborted, including the record | Error returned, not stored; a retry re-evaluates; nothing was posted |

Redis is **not** involved in idempotency.

## C8. API Specification (v1)

All endpoints under `/api/v1`. JSON. Money always as integer `amountPaise`. Lists are paginated (`page`, `size`, max 100).

| Method | Path | Role | Notes |
|---|---|---|---|
| POST | `/auth/register` | public | email, password (min 10 chars), fullName → 201 |
| POST | `/auth/login` | public | → `{accessToken, tokenType, expiresIn}`; generic error on failure |
| GET | `/auth/me` | USER/ADMIN | current user |
| POST | `/accounts` | USER | create INR account for the current user |
| GET | `/accounts` | USER | my accounts |
| GET | `/accounts/{id}` | USER (owner) | 404 if not owner |
| GET | `/accounts/{id}/balance` | USER (owner) | from projection |
| GET | `/accounts/{id}/transactions` | USER (owner) | paginated history with direction |
| POST | `/transfers` | USER | `Idempotency-Key`; `{sourceAccountId, destinationAccountNumber or destinationAccountId, amountPaise, description}` → 201 |
| POST | `/withdrawals` | USER | `Idempotency-Key`; debit own account, credit SYS_PAYOUT |
| GET | `/transactions/{id}` | USER (party) / ADMIN | includes journal entries |
| POST | `/admin/deposits` | ADMIN | `Idempotency-Key`; fund a customer account from SYS_FUNDING |
| POST | `/admin/transactions/{id}/reversal` | ADMIN | `Idempotency-Key`; `{reason}`; 409 if already reversed; 422 if reversing would make a customer balance negative |
| PATCH | `/admin/accounts/{id}/status` | ADMIN | ACTIVE/FROZEN/CLOSED; audited |
| GET | `/admin/overview` | ADMIN | totals: accounts, users, volume, transactions today, open risk events, last balance check |
| GET | `/admin/accounts` | ADMIN | filter by status/type |
| GET | `/admin/transactions` | ADMIN | filter by type, date range, account |
| GET | `/admin/audit-logs` | ADMIN | paginated |
| POST | `/admin/balance-checks` | ADMIN | run a consistency check now |
| GET | `/admin/balance-checks` | ADMIN | report history; `GET /admin/balance-checks/{id}` for details |
| POST | `/admin/reconciliation/batches` | ADMIN | multipart CSV + periodStart + periodEnd |
| GET | `/admin/reconciliation/batches` | ADMIN | list; `GET .../{id}` summary; `GET .../{id}/items?result=` |
| GET | `/admin/risk-events` | ADMIN | filter by status, rule, user |
| PATCH | `/admin/risk-events/{id}` | ADMIN | `{status: REVIEWED or DISMISSED, note}` |

Status codes: 200/201; 400 validation; 401 unauthenticated; 403 wrong role; 404 not found / not owner; 409 idempotency key reuse, duplicate email, already reversed, duplicate reconciliation file, 🔧 idempotency request still in progress (`IDEMPOTENCY_REQUEST_IN_PROGRESS`, with `Retry-After`), concurrent overlapping reconciliation (`RECONCILIATION_CONFLICT`); 🔧 413 upload too large; 422 business rule (insufficient funds, frozen account, same account, over the limit, reversal of a reversal); 429 rate limited; 500 generic, never leaking internals; 🔧 503 `LOCK_TIMEOUT` (safe to retry with the same key).

🔧 `GET /admin/overview` also returns `failedOutboxEvents`.

## C9. Transfer Flow (Day 4–5 implementation target) 🔧 Enhanced

```
TransferController.post(jwt, Idempotency-Key, body)
 └─ TransferFacade.transfer(...)            // NOT @Transactional; retries the whole call on 40P01/40001 (max 3)
     ├─ TransferService.execute(...)        // @Transactional (READ COMMITTED) → returns TransferResult
     │   1. Business validation: amount > 0, ≤ max, src ≠ dst, INR   → thrown 422, nothing stored
     │   2. Source account owned by jwt.userId?                      → thrown 404, nothing stored
     │   3. IdempotencyService.begin(...)  → Replay | Conflict (409) | Started
     │   4. outcome = LedgerPostingService.post(TRANSFER, src, dst, amount, key)
     │        lock both accounts ORDER BY id FOR UPDATE → check ACTIVE + balance
     │        → Posted: insert transaction + 2 legs (triggers validate them and update balances)
     │        → Rejected(code): nothing inserted
     │   5a. Posted   → idempotency.complete(201, body, txnId); audit TRANSACTION_POSTED;
     │                  outbox.enqueue(TRANSACTION_POSTED, txnId)                      (Day 8)
     │   5b. Rejected → idempotency.complete(422, body, null);  audit TRANSACTION_REJECTED;
     │                  outbox.enqueue(TRANSACTION_REJECTED, auditId)                     (Day 8)
     │   6. return the result normally → COMMIT
     │   COMMIT → deferred triggers check the legs and that the idempotency record is completed,
     │            or the whole DB transaction rolls back
     └─ catch, after the transaction has ended (🔧F both use TransactionTemplate, PROPAGATION_REQUIRES_NEW):
          - BusinessRuleException from steps 1–2 → AuditService.recordRejection(...)
                audit TRANSACTION_REJECTED + outbox.enqueue(TRANSACTION_REJECTED, auditId)  (Day 8)
          - any other exception (DB error, lock timeout, bug) → AuditService.recordFailure(...)
                audit TRANSACTION_FAILED only (not a risk input)
          - ResourceNotFoundException (404), validation (400) and idempotency 409s: not audited
          - rethrow → GlobalExceptionHandler → 422 / 404 / 409 / 500 / 503
 Controller maps TransferResult → 201, 422, or the replayed response (+ Idempotent-Replayed header).
 Risk evaluation: OutboxPoller (C12), in its own transaction, never part of the posting.
```

🔧 **Why rejections found after locking are returned, not thrown:** Spring rolls back when a `RuntimeException` leaves a `@Transactional` method. A thrown `InsufficientFundsException` would therefore erase the stored 422 idempotency record and its audit row, and the retry promise in C7 would break. `noRollbackFor` is avoided on purpose: it's easy to apply it later to a code path that has already inserted rows. Failures in steps 1–2 are still thrown, because nothing has been written yet.

🔧 **Why `recordRejection` / `recordFailure` use `TransactionTemplate` and run outside the transaction:**
- `@Transactional(REQUIRES_NEW)` only works when the call goes through the Spring proxy. A call from inside the same bean (`this.record...`) silently joins the outer transaction, so the audit row would be rolled back with it.
- An explicit `TransactionTemplate` always starts a real new transaction, wherever it is called from.
- Calling it only after the outer transaction has ended means a request never holds two pooled connections at once, which avoids exhausting the pool under load.

The same pattern is used by `WithdrawalService`, deposits and reversals.

## C10. Security Design (Day 2)
- Stateless `SecurityFilterChain`, CSRF disabled (no cookies), CORS restricted to the dashboard origin from config.
- Public: `/api/v1/auth/register`, `/api/v1/auth/login`, `/actuator/health`, Swagger UI (local/dev profile only).
- `/api/v1/admin/**` requires `ROLE_ADMIN`; everything else requires authentication.
- JWT claims: `sub` = user UUID, `role`, `iat`, `exp`, `iss=ledgercore`. Map `role` → `ROLE_<role>` authority.
- Ownership checks live in services (`AccountAccessService.requireOwned(accountId, userId)`), not controllers.
- Admin bootstrap: on startup, if `LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL` and `LEDGERCORE_BOOTSTRAP_ADMIN_PASSWORD` are set and no admin exists, create one. Never hardcoded.
  - 🔧F The app role can't insert `role` (C6.6), so `AdminBootstrapRunner` (an `ApplicationRunner`) opens a short-lived `SingleConnectionDataSource` with the **owner credentials** (`spring.datasource.url` with `spring.flyway.user` / `spring.flyway.password`).
  - In one transaction it checks that no ADMIN exists, inserts the admin with a BCrypt hash from the same `PasswordEncoder`, and writes an `ADMIN_BOOTSTRAPPED` audit row. Then it closes the connection.
  - This is the only runtime use of owner credentials. Tests create admins the same way, through an owner `DataSource` helper (`TestData.createAdmin()`).
- Login errors are generic ("Invalid credentials"); the same response for unknown email and wrong password.
- 🔧 Rate limiting (Day 8): Redis fixed-window counter on `/auth/login` (per client IP) and on money-moving endpoints (per user), done in **one atomic Lua script** (C13).
  - The client IP comes from `request.getRemoteAddr()` after Tomcat's `RemoteIpValve` has applied `X-Forwarded-For` **only from configured trusted proxies**. The header is never read directly.
  - If Redis is down, money-moving endpoints **fail open**: correctness is enforced by PostgreSQL.
  - `/auth/login` falls back to an in-process limiter, so a Redis outage doesn't remove brute-force protection.
  - Every skip is logged and counted.

## C11. Environment Variables (`.env.example`)
```
# Bootstrap superuser: used only by the postgres image and the init script
POSTGRES_DB=ledgercore
POSTGRES_USER=postgres
POSTGRES_PASSWORD=change-me
# 🔧 Project roles created by docker/postgres-init/01-roles.sh (C6.6)
LEDGERCORE_DB_OWNER_USER=ledgercore_owner
LEDGERCORE_DB_OWNER_PASSWORD=change-me-owner
LEDGERCORE_DB_APP_USER=ledgercore_app
LEDGERCORE_DB_APP_PASSWORD=change-me-app
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/ledgercore
REDIS_HOST=redis
REDIS_PORT=6379
LEDGERCORE_JWT_SECRET=replace-with-at-least-32-random-bytes-base64
LEDGERCORE_JWT_TTL_MINUTES=15
LEDGERCORE_CORS_ALLOWED_ORIGINS=http://localhost:5173
LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL=
LEDGERCORE_BOOTSTRAP_ADMIN_PASSWORD=
LEDGERCORE_MAX_TRANSACTION_PAISE=100000000
# 🔧 Regex of reverse-proxy addresses allowed to set X-Forwarded-For (C13)
LEDGERCORE_TRUSTED_PROXIES=127\.0\.0\.1|0:0:0:0:0:0:0:1
# 🔧 Outbox poller (C12)
LEDGERCORE_OUTBOX_ENABLED=true
SPRING_PROFILES_ACTIVE=local
```
The application must **fail at startup** if `LEDGERCORE_JWT_SECRET` is missing or too short. 🔧 Same for a missing `LEDGERCORE_DB_APP_PASSWORD` or `LEDGERCORE_DB_OWNER_PASSWORD`.

## C12. Transactional Outbox for Risk Evaluation (Day 8) 🔧 New

**Problem:** with `@TransactionalEventListener(AFTER_COMMIT)`, the event exists only in memory. If the app crashes, is redeployed, or the listener throws after the posting commits, the risk evaluation is lost silently, and nothing records that it was missed.

**Options considered:**

| Option | Verdict |
|---|---|
| Evaluate risk synchronously inside the posting transaction | Rejected. A rule bug or slow query would roll back or slow down money movement, which contradicts D10. |
| Periodically scan `transactions` past a "last processed" timestamp | Rejected. Commit order isn't `created_at` order, so concurrent commits can be skipped past the watermark. A subtle bug that's hard to test. |
| **Transactional outbox in PostgreSQL** | **Chosen.** One table, written atomically with the posting and polled by the same application. No Kafka, no new infrastructure. A standard pattern you can explain in an interview. |

**Event lifecycle:**
1. **Enqueue** (inside the posting or rejection transaction):

   ```sql
   INSERT INTO outbox_events (event_type, aggregate_id, payload)
   VALUES (:type, :aggregateId, :payload::jsonb)
   ON CONFLICT (event_type, aggregate_id) DO NOTHING;
   ```

   If the posting rolls back, the event disappears with it. If the posting commits, the event is guaranteed to exist.
2. **Poll** 🔧F: each run processes **up to `batch-size` events (default 50), one event per transaction**. The claim query below therefore uses `LIMIT 1`, and the Java loop runs it up to `batch-size` times:

   ```java
   @Scheduled(fixedDelayString = "${ledgercore.outbox.poll-interval-ms:1000}")
   public void poll() {
     if (!props.enabled()) return;
     for (int i = 0; i < props.batchSize(); i++) {                 // up to 50 events per run
       ProcessResult r = tx.execute(this::processOne);             // one event per transaction
       if (r == ProcessResult.EMPTY) return;                       // nothing due: stop early
       if (r instanceof ProcessResult.Failed f) {                  // record the failure in a 2nd tx
         tx.executeWithoutResult(s -> outbox.recordFailure(f.eventId(), f.error(), props.maxAttempts()));
       }
     }
   }

   private ProcessResult processOne(TransactionStatus status) {
     Optional<OutboxEvent> claimed = outbox.claimNext();           // SQL below
     if (claimed.isEmpty()) return ProcessResult.EMPTY;
     OutboxEvent event = claimed.get();
     try {
       riskEngine.evaluate(event);                                 // risk_events ... ON CONFLICT DO NOTHING
       outbox.markProcessed(event.id());
       return ProcessResult.PROCESSED;
     } catch (RuntimeException ex) {
       status.setRollbackOnly();                                   // undo partial risk_events, release lock
       return new ProcessResult.Failed(event.id(), ex.getClass().getSimpleName() + ": " + ex.getMessage());
     }
   }
   ```

   `tx` is a `TransactionTemplate`. An exception thrown by `claimNext` or `recordFailure` (e.g. the database is down) ends the run, and the next tick tries again. A failed event's `next_attempt_at` moves into the future, so the same run doesn't claim it again.

   ```sql
   -- outbox.claimNext()
   SELECT * FROM outbox_events
    WHERE status = 'PENDING' AND next_attempt_at <= now()
    ORDER BY next_attempt_at, created_at
    LIMIT 1
    FOR UPDATE SKIP LOCKED;
   -- RiskEngine.evaluate(event) → INSERT INTO risk_events (..., source_outbox_event_id)
   --                               ON CONFLICT (source_outbox_event_id, rule_code) DO NOTHING
   UPDATE outbox_events SET status = 'PROCESSED', processed_at = now() WHERE id = :id;
   ```

3. **Retry on failure:** the processing transaction rolls back. A second short transaction then records the failure:

   ```sql
   UPDATE outbox_events
      SET attempts        = attempts + 1,
          last_error      = left(:error, 1000),
          next_attempt_at = now() + least(power(2, attempts + 1), 300) * interval '1 second',
          status          = CASE WHEN attempts + 1 >= :maxAttempts THEN 'FAILED' ELSE 'PENDING' END
    WHERE id = :id;
   ```

   The default is `max-attempts = 10`. The waits between attempts are 2, 4, 8 … 256, then 300 s, so an event becomes FAILED about 13.5 minutes after its first failure. FAILED events show up in the `ledgercore.outbox.failed` gauge, in `failedOutboxEvents` on `GET /admin/overview`, and in a WARN log.

4. 🔧F **Recovering FAILED events (manual, documented in DEPLOYMENT.md).** After fixing the cause (for example, deploying a corrected rule), the owner runs:

   ```sql
   SELECT id, event_type, aggregate_id, attempts, last_error FROM outbox_events WHERE status = 'FAILED';
   UPDATE outbox_events
      SET status = 'PENDING', attempts = 0, next_attempt_at = now(), last_error = NULL
    WHERE status = 'FAILED' AND id = :id;
   ```

   Requeueing is always safe, because the consumer is idempotent (`UNIQUE (source_outbox_event_id, rule_code)`).

🔧F **What is guaranteed, stated precisely:**
- Every committed posting or rejection is **durably recorded** as an outbox event in the same database transaction. A crash can't lose it.
- It is **evaluated once processing succeeds**. Transient failures are retried automatically.
- An event that reaches **FAILED is not evaluated, and produces no risk flag, until an operator requeues it and it then succeeds**. So evaluation is eventual only for events that eventually succeed. FAILED events are visible and recoverable, never silently dropped.

**Duplicate-processing protection** (at-least-once delivery plus an idempotent consumer, so each risk event is effectively created once):
- `FOR UPDATE SKIP LOCKED`: two poller threads, or two app instances, never process the same row at the same time.
- Writing the risk events and marking the event PROCESSED happen in **one** DB transaction. A crash in between rolls back both, and the event is processed again later. "Processed but not marked" can't happen.
- `UNIQUE (source_outbox_event_id, rule_code)` on `risk_events`: even an accidental reprocess can't create a duplicate flag.
- `UNIQUE (event_type, aggregate_id)` on `outbox_events`: one event per fact.

**Deterministic rules:** rules evaluate their time windows relative to the event's `payload.occurredAt`, not `now()`. An event processed late, after a crash, gives the same result as one processed immediately.

**Crash scenario:** the posting commits, then the app crashes before the poller runs. On restart the poller finds the PENDING row and evaluates it once (if evaluation succeeds; otherwise the retry and FAILED path above applies).

**Retention:** PROCESSED rows are kept; the app role has no DELETE. Archiving them is a future owner-run task (documented limitation).

## C13. Redis Rate Limiter (Day 8) 🔧 New

**Atomic counter:** `src/main/resources/redis/rate_limit.lua`

```lua
-- KEYS[1] = rl:{scope}:{identifier}:{windowIndex}    ARGV[1] = ttl seconds
local count = redis.call('INCR', KEYS[1])
local ttl = redis.call('TTL', KEYS[1])
if ttl < 0 then                      -- -1 = no expiry: first hit, or a legacy/broken key
  redis.call('EXPIRE', KEYS[1], ARGV[1])
  ttl = tonumber(ARGV[1])
end
return {count, ttl}
```

```java
private static final RedisScript<List> RATE_LIMIT =
    RedisScript.of(new ClassPathResource("redis/rate_limit.lua"), List.class);

long window = props.windowSeconds();                        // e.g. 60
long windowIndex = Instant.now().getEpochSecond() / window;
String key = "rl:%s:%s:%d".formatted(scope, identifier, windowIndex);
List<Long> r = redis.execute(RATE_LIMIT, List.of(key), String.valueOf(window + 5));
boolean allowed = r.get(0) <= limit;                        // r.get(1) → Retry-After
```

- Redis runs a script atomically, so a crash in the application can't split INCR from EXPIRE.
- The script also repairs any key that already has no TTL.
- The window index is part of the key, so even a key that somehow lost its TTL stops being used once its window ends. It can't block a user forever.

**Client IP behind a proxy:** never read `X-Forwarded-For` directly. Let Tomcat's `RemoteIpValve` rewrite `request.getRemoteAddr()`, and only for addresses you trust:

```yaml
server:
  forward-headers-strategy: native
  tomcat:
    remoteip:
      internal-proxies: ${LEDGERCORE_TRUSTED_PROXIES:127\.0\.0\.1|0:0:0:0:0:0:0:1}
      remote-ip-header: x-forwarded-for
      protocol-header: x-forwarded-proto
```

Set `LEDGERCORE_TRUSTED_PROXIES` explicitly to the nginx address on EC2. Spring's default regex trusts every private range, which is too broad inside Docker networks. A client that sends its own `X-Forwarded-For` from an untrusted address is limited by its real address.

🔧F **`RateLimitFilter` placement in the Spring Security filter chain.** Per-user limits need the authenticated principal. So the filter must run **after** `BearerTokenAuthenticationFilter` has validated the JWT and filled the `SecurityContext`, and **before** `AuthorizationFilter`:

```java
@Bean
SecurityFilterChain api(HttpSecurity http, RateLimitFilter rateLimitFilter) throws Exception {
  http
    .csrf(c -> c.disable())
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(a -> a
        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
        .requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
        .anyRequest().authenticated())
    .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
    .addFilterAfter(rateLimitFilter, BearerTokenAuthenticationFilter.class);   // principal is available here
  return http.build();
}

// RateLimitFilter is a @Component (OncePerRequestFilter). Spring Boot would ALSO register any
// Filter bean as a plain servlet filter, running it a second time, outside the security chain
// and without a principal. Disable that automatic registration:
@Bean
FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter f) {
  FilterRegistrationBean<RateLimitFilter> r = new FilterRegistrationBean<>(f);
  r.setEnabled(false);
  return r;
}
```

Filter logic:
- `POST /api/v1/auth/login` → key on `request.getRemoteAddr()`, already corrected by `RemoteIpValve`.
- Money-moving endpoints (`POST /api/v1/transfers`, `/withdrawals`, `/admin/deposits`, `/admin/transactions/*/reversal`) → key on the principal: `SecurityContextHolder.getContext().getAuthentication()` is a `JwtAuthenticationToken`, and `getName()` returns the `sub` claim, the user UUID.
- No authenticated principal on a money endpoint → don't count it; let `AuthorizationFilter` return 401.
- Requests with an invalid or expired token are rejected with 401 by `BearerTokenAuthenticationFilter` before they reach this filter, so they never consume quota.
- Anything else passes through.

**Redis outage policy:**

| Endpoint | When Redis is down | Why |
|---|---|---|
| Money-moving endpoints | **Fail open** | Correctness is enforced by PostgreSQL (locks, CHECK, idempotency), not by the limiter. Failing closed would turn a Redis outage into a payment outage. |
| `/auth/login` | **In-process fallback limiter**: 10 attempts/min per IP, a `ConcurrentHashMap` capped at 10,000 keys and cleared every window | Failing open here would remove brute-force protection exactly when Redis is down. Per instance only (documented). BCrypt's cost also slows guessing. |

- `spring.data.redis.timeout=200ms`.
- After a Redis error, Redis is skipped for 30 s (a simple flag) so requests don't each pay the timeout.
- Each skip increments `ledgercore.ratelimit.redis_unavailable` and logs a rate-limited WARN.

**Security implication of fail-open (documented):** during an outage, money endpoints have no per-user request cap. Accepted because no financial invariant depends on the limiter, and the risk engine still flags velocity abuse through the outbox.


---

# PART D — THE 10-DAY PLAN

| Day | Theme | Spec phases | Modules |
|---|---|---|---|
| 1 | Architecture, design and project foundation | 1 + 2 | common |
| 2 | Authentication and accounts | 3 | auth, user, account |
| 3 | Double-entry ledger and immutable journal | 4 | ledger, audit |
| 4 | Transfer engine, withdrawals and row-level locking | 5 | transaction, ledger |
| 5 | Idempotency, deadlocks and failure scenarios | 6 | idempotency |
| 6 | Reversals, audit trail and balance verification | 4 (reversals) + 7 | ledger, audit |
| 7 | Settlement reconciliation | 8 | reconciliation |
| 8 | Risk engine, Redis rate limiting and caching | 9 | risk, common |
| 9 | Admin dashboard (React + TypeScript) | 10 | frontend |
| 10 | Load tests, CI/CD, Docker, EC2, monitoring and docs | 11 | all |

---

## DAY 1 — Architecture, Design and Project Foundation

**Goal:** an approved design and a running, empty Spring Boot service connected to PostgreSQL through Flyway, inside Docker Compose, with a working Testcontainers test.

### Concepts to teach
- Modular monolith vs microservices, and why a monolith fits this project.
- Why PostgreSQL is the source of truth and Redis is not.
- ACID, transactions, isolation levels (overview only; the details come on Day 4).
- Double-entry bookkeeping basics: debit, credit, contra accounts, why balances are derived.
- Why money is stored as integer paise.
- Flyway: versioned migrations, why `ddl-auto=validate`.
- Testcontainers: why real PostgreSQL beats H2 for this project.

### Tasks
1. **Present the Part C decisions (D1–D15)** with trade-offs. Ask the team to approve or change them. Record the answers in `docs/DECISIONS.md`.
2. Write the design docs:
   - `docs/ARCHITECTURE.md` — module diagram (Mermaid), request flow, the PostgreSQL/Redis responsibilities.
   - `docs/DATABASE.md` — ER diagram (Mermaid) and a table-by-table explanation (why each table exists, keys, constraints, indexes) from C3.
   - `docs/API.md` — endpoint table from C8 with request/response examples.
   - `docs/CONCURRENCY.md` — first draft from C5 and C7.
   - `docs/FAILURE_ANALYSIS.md` — each of the 7 problems in B1: what goes wrong, which mechanism prevents it, which test proves it.
3. Generate the project (start.spring.io or by hand): Java 21, Maven, group `com.ledgercore`, artifact `ledgercore`, in `backend/`. Dependencies: Web, Data JPA, Validation, Security, OAuth2 Resource Server, PostgreSQL driver, Flyway (core + `flyway-database-postgresql`), Data Redis, Actuator, Micrometer Prometheus registry, springdoc-openapi, Testcontainers (postgresql, junit-jupiter), Spring Boot Testcontainers support. Pin and record versions.
4. `application.yml` with environment-variable placeholders, `open-in-view: false`, `ddl-auto: validate`, Flyway enabled, Actuator exposing `health,info,metrics,prometheus`.
5. `docker-compose.yml` with `postgres` (named volume, healthcheck) and `redis` (healthcheck). The backend container comes on Day 10. Root `.env.example`, `.gitignore`. 🔧 Mount `docker/postgres-init/` into `/docker-entrypoint-initdb.d/` so the owner and app roles exist (C6.6). Configure two sets of credentials: `spring.flyway.user` = owner, `spring.datasource.username` = app.
6. `V1__baseline.sql`? **No** — keep migrations meaningful. On Day 1 add only `V0_1__enable_extensions.sql` if needed (`pgcrypto` is not needed for `gen_random_uuid()` on PG13+). It is fine to have zero migrations until Day 2; Flyway must still be configured.
7. `common` module:
   - `GlobalExceptionHandler` (`@RestControllerAdvice`) returning `ProblemDetail` with `code`, `traceId`, and field errors for validation.
   - Base exceptions: `BusinessRuleException` (422), `ResourceNotFoundException` (404), `ConflictException` (409).
   - `Money` utility: parse/format paise ↔ rupees for display, `Math.addExact`-based helpers.
   - A temporary `SecurityConfig` that permits `/actuator/health` and Swagger, denies everything else (replaced on Day 2).
8. 🔧 Test support: `IntegrationTestBase` with a singleton `PostgreSQLContainer` that runs the same roles init script, wired with `@DynamicPropertySource` (Flyway as owner, the application as `ledgercore_app`). It also exposes `appDataSource()` and `superuserDataSource()` for raw-SQL tests. `@ServiceConnection` isn't used because it would connect the application as the superuser and hide privilege bugs (C6.6).
9. Tests: `ApplicationContextIT` (context loads against Testcontainers PostgreSQL, Flyway runs), `MoneyTest` (unit), `GlobalExceptionHandlerTest` (MockMvc slice).
10. Create `PROGRESS.md` from Part G and `README.md` (setup steps so far).

### Commands
```bash
cd backend
./mvnw -v
docker compose up -d postgres redis       # from the repo root
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
curl http://localhost:8080/actuator/health
./mvnw verify
```

### Acceptance criteria
- [ ] Decisions D1–D15 approved (or changed) and recorded in `docs/DECISIONS.md`.
- [ ] ARCHITECTURE, DATABASE, API, CONCURRENCY and FAILURE_ANALYSIS docs exist and match Part C.
- [ ] App starts locally against Docker Compose PostgreSQL; `/actuator/health` returns `UP`.
- [ ] 🔧 The application connects as `ledgercore_app` (a test asserts `SELECT current_user`); Flyway runs as `ledgercore_owner`.
- [ ] Swagger UI loads at `/swagger-ui.html` (local profile).
- [ ] `./mvnw verify` passes, including a Testcontainers integration test.
- [ ] No secrets in the repository.

### Interview focus
Why a modular monolith? Why not H2? Why paise in BIGINT? What does Flyway `validate` protect against?

---

## DAY 2 — Authentication and Accounts

**Goal:** users can register, log in, get a JWT and manage their own INR accounts; admins are separated by role; nobody can read anyone else's accounts.

### Concepts to teach
- Authentication vs authorization; the Spring Security filter chain.
- BCrypt: salts, work factor, why not SHA-256 for passwords.
- JWT structure (header, payload, signature), HS256, expiry, why stateless; the risks (no revocation in v1).
- `@PreAuthorize` vs URL rules; method security.
- IDOR (insecure direct object reference) and why 404 for non-owned accounts.
- JPA entities, `@Version`, `@Enumerated(EnumType.STRING)`, why entities are not returned from controllers (DTOs as Java `record`s).

### Tasks
1. Migrations `V1__create_users.sql`, `V2__create_accounts.sql` exactly as in C3, including the seeded system accounts `SYS_FUNDING` and `SYS_PAYOUT` (`allow_negative = true`). 🔧 Each migration ends with its grants from C6.6.
2. `user`: `User` entity (🔧F `role` and `enabled` are `insertable = false`, initialised to `USER` / `true`), `UserRepository`, `Role` enum.
3. `auth`: `RegisterRequest`, `LoginRequest`, `TokenResponse` records with Bean Validation; `AuthService` (register with normalised lower-case email and duplicate check → 409; login with a generic error); `JwtService` using `NimbusJwtEncoder`; `SecurityConfig` per C10; `JwtProperties` (`@ConfigurationProperties`, validated, fail-fast if the secret is short); admin bootstrap runner (🔧F using owner credentials, C10).
4. `account`: `Account` entity (read/metadata only — balances are never changed through JPA; 🔧 `balance_paise` mapped `insertable = false, updatable = false`, and every column except `status`, `updated_at`, `version` mapped `updatable = false`), `AccountRepository`, `AccountService` (create, list mine, get mine, balance), `AccountAccessService.requireOwned(...)`, `AccountController`. Account numbers: `LC` + 10 random digits with a retry on the unique violation.
5. Admin endpoints for this day: `GET /admin/accounts`, `PATCH /admin/accounts/{id}/status` (the audit log write is added on Day 3, leave a TODO noted in PROGRESS.md). 🔧F A status change on a SYSTEM account → 422 `SYSTEM_ACCOUNT_IMMUTABLE`.
6. `CurrentUser` helper to read the user UUID from the JWT (`@AuthenticationPrincipal Jwt`).

### Tests (Testcontainers + MockMvc, full Spring context)
- Register → 201; duplicate email (any case) → 409; weak password → 400.
- Login success returns a token; wrong password and unknown email return the **same** 401 body.
- Calling a protected endpoint without a token → 401; with an expired/tampered token → 401.
- USER calling `/admin/**` → 403 (**Scenario G, part 1**).
- User A reading user B's account / balance → 404 (**Scenario G, part 2**).
- Account creation sets INR, ACTIVE, balance 0. 🔧 A DB test connected as `ledgercore_app` proves `UPDATE accounts SET balance_paise = ...` fails with permission denied (`42501`). The guard trigger and the CHECK constraint are tested on Day 3.
- Unit: `JwtService` round trip; `JwtProperties` rejects a short secret.
- 🔧F Registration creates a `USER`. `AdminBootstrapRunner` creates exactly one ADMIN through owner credentials, with an `ADMIN_BOOTSTRAPPED` audit row (Day 3 adds the audit table), and does nothing on a second start.
- 🔧F As `ledgercore_app`: `INSERT INTO users (..., role) VALUES (..., 'ADMIN')` → `42501`; `INSERT INTO accounts (..., type) ...` → `42501`.
- 🔧F PATCH status of `SYS_FUNDING` → 422 `SYSTEM_ACCOUNT_IMMUTABLE`.

### Acceptance criteria
- [ ] Register/login/me work end-to-end; passwords stored as BCrypt hashes only.
- [ ] RBAC enforced; ownership enforced; Scenario G tests pass.
- [ ] No user ID is ever read from the request body or query for authorization.
- [ ] Swagger shows the endpoints with a bearer-auth button.
- [ ] `./mvnw verify` passes.

### Interview focus
How does Spring Security validate a JWT? Why can't you revoke a JWT and what would you do about it? What is IDOR? Why BCrypt?

---

## DAY 3 — Double-Entry Ledger and Immutable Journal

**Goal:** a posting engine that the **database itself** refuses to let produce unbalanced, modified or deleted financial history.

### Concepts to teach
- The accounting equation, debits/credits, contra accounts; our sign convention (D3); why the sum of all balances is 0.
- Why a CHECK constraint can't validate across rows; triggers; **deferred constraint triggers** and when they fire.
- `txid_current()` and why we bind journal entries to the creating DB transaction.
- Append-only tables, reversal vs edit, why auditors need this.
- JPA vs native SQL vs JDBC for financial writes (C4 table) — the team must be able to argue this.
- Custom SQLSTATE codes and translating them into Java exceptions.

### Tasks
1. `V3__create_ledger.sql`: `transactions`, `journal_entries`, all constraints and indexes from C3, all triggers from C6 (adapt and explain line by line). 🔧 This includes the semantic transaction trigger (C6.1), leg validation + `UNIQUE (transaction_id, direction)` (C6.2), the balance trigger and its guard on `accounts` (C6.3), the exact-two-legs deferred check (C6.4) and the grants (C6.6).
2. `V4__create_audit_logs.sql`: `audit_logs` + append-only triggers.
3. 🔧 Role separation is **mandatory** and already set up on Day 1 (C6.6). Today, add `GrantMatrixIT`, which reads `information_schema.role_table_grants` and `information_schema.column_privileges` for `ledgercore_app` and asserts they match the C6.6 matrix for the ledger tables.
4. `ledger`:
   - 🔧 `PostingRequest` (type, sourceAccountId, destinationAccountId, amountPaise, initiatedBy, idempotencyKey, description, reversesTransactionId). Legs are derived (C4); callers can't supply arbitrary legs.
   - `LedgerRepository` using `JdbcClient`: `lockAccounts(Set<UUID>)` (ordered `FOR UPDATE`), `insertTransaction`, `insertEntry`. 🔧 No `applyBalanceDelta`: the database updates the projection (C6.3).
   - `LedgerPostingService.post(...)` — `@Transactional(propagation = MANDATORY)` so it can never run outside a caller's transaction. Generates `reference`. Checks status ACTIVE and sufficient funds for customer accounts after locking. Uses `Math.addExact`. 🔧 Returns `PostingOutcome` (`Posted` / `Rejected(code)`) instead of throwing for business rejections (C9).
   - Read models: `TransactionView`, `JournalEntryView` (JPA `@Immutable` or JDBC queries).
   - `LedgerExceptionTranslator`: 🔧 maps SQLSTATEs `LC001`–`LC009` (🔧F), `23514` and the reversal `23505` to domain exceptions, per the C6 table.
5. `audit`: 🔧F the `AuditAction` enum (C3) plus `V4` `CHECK (action IN (...))`; `AuditService.record(actor, AuditAction, entityType, entityId, details)` (joins the caller's transaction), plus 🔧 `recordRejection(...)` (`TRANSACTION_REJECTED`) and `recordFailure(...)` (`TRANSACTION_FAILED`). Both use a `TransactionTemplate` with `PROPAGATION_REQUIRES_NEW` (not an annotated self-call) and are only called after the main transaction has ended (C9). Wire the account status change from Day 2 to `record`.
6. Admin deposit `POST /admin/deposits`, so tests and demos can fund accounts. 🔧 It already requires the `Idempotency-Key` header and stores it in `transactions.idempotency_key`; the UNIQUE constraint prevents a duplicate posting with the same key. Full replay behaviour comes on Day 5; note this in PROGRESS.md.

### Tests (all Testcontainers, many using raw JDBC to attack the database directly)
- Posting a balanced 2-leg transaction succeeds; balances and the global sum (0) are correct.
- **Scenario D** 🔧 (raw SQL as `ledgercore_app`):
  - a TRANSFER of 100 with legs DEBIT 100 / CREDIT 90 → the CREDIT insert fails with `LC005`;
  - a TRANSFER with only its DEBIT leg → COMMIT fails with `LC001`.
  - Nothing persisted in either case.
- A transaction row with zero entries → COMMIT fails.
- A single-leg transaction → fails.
- Appending a balanced pair of legs to an **already committed** transaction → fails with `LC002`.
- **Scenario E:** `UPDATE journal_entries ...`, `DELETE FROM journal_entries ...`, `TRUNCATE journal_entries` → rejected with `LC003`. Same for `transactions` and `audit_logs`.
- A posting that would make a customer balance negative → `Rejected(INSUFFICIENT_FUNDS)` from the application check. 🔧 Separately, raw-SQL legs that would overdraw a customer account fail with `23514` when the balance trigger applies them (CHECK constraint).
- 🔧 **Balanced but semantically invalid** (raw SQL as `ledgercore_app`; each fails and nothing persists):
  - a third leg (a second DEBIT) → `23505` on `UNIQUE (transaction_id, direction)`;
  - DEBIT 50 + CREDIT 50 on a transaction of 100 → `LC005`;
  - a DEBIT on an unrelated account, balanced by a CREDIT on the destination → `LC005`;
  - swapped directions (CREDIT on the source, DEBIT on the destination) → `LC005`.
- 🔧 **Invalid account mappings** (`LC004`): DEPOSIT from a customer account; DEPOSIT from `SYS_PAYOUT`; WITHDRAWAL to a customer account; TRANSFER into `SYS_FUNDING`; TRANSFER initiated by someone who doesn't own the source; DEPOSIT initiated by a USER.
- 🔧 **Direct balance modification:**
  - as `ledgercore_app`, `UPDATE accounts SET balance_paise = 999` → `42501`;
  - as the superuser → `LC006` (guard trigger);
  - `INSERT` of an account with `balance_paise = 500` → `LC006`;
  - after valid postings, `balance_paise` equals the journal sum.
- 🔧F **Account status in the database** (`AccountStatusDbIT`, raw SQL as `ledgercore_app`): a DEPOSIT, TRANSFER, WITHDRAWAL or REVERSAL touching a FROZEN or CLOSED account → `LC009`.
  - Concurrency: transaction A inserts a posting on C1 and stays open. Transaction B's `UPDATE accounts SET status = 'FROZEN'` on C1 waits until A commits.
  - The other order: B freezes C1 and stays open; A's posting waits, then fails with `LC009` after B commits.
- 🔧F **Account integrity** (`AccountIntegrityIT`, as `ledgercore_app`):
  - INSERT naming `type`, `system_code`, `allow_negative`, `status` or `balance_paise` → `42501`;
  - a customer account for an ADMIN, a disabled user or an unknown user → `LC008`;
  - `UPDATE accounts SET status = 'FROZEN'` on `SYS_FUNDING` → `LC008`;
  - an INSERT with only the granted columns creates an ACTIVE CUSTOMER account with balance 0.
- 🔧F `AuditActionContractIT`: the `AuditAction` enum values equal the `audit_logs` CHECK values; an INSERT with an unknown action → `23514`.
- A posting against a FROZEN account → 422.
- Calling `LedgerPostingService.post` without a transaction → `IllegalTransactionStateException`.
- Admin deposit end-to-end: balance updated, journal entries visible via `GET /transactions/{id}`.

### Acceptance criteria
- [ ] Unbalanced, empty, single-leg and late-appended postings are all rejected **by PostgreSQL**.
- [ ] UPDATE/DELETE/TRUNCATE on journal_entries, transactions and audit_logs are rejected by PostgreSQL.
- [ ] 🔧 Balanced-but-invalid, wrong-account, wrong-direction and wrong-amount postings are rejected by PostgreSQL.
- [ ] 🔧 `balance_paise` can't be changed by the app role or by any direct statement; it changes only through journal inserts.
- [ ] 🔧 The app role's grants match C6.6 (`GrantMatrixIT`), 🔧F including the column-level INSERT grants on `users` and `accounts`.
- [ ] 🔧F Postings on non-ACTIVE accounts and SYSTEM-account tampering are rejected by PostgreSQL.
- [ ] Only `LedgerPostingService` writes financial tables (verify by search; document).
- [ ] Scenario D and E tests pass.
- [ ] `docs/DATABASE.md` updated with the trigger explanation.

### Interview focus
Explain your deferred constraint trigger. Why not validate in Java only? What happens if someone runs `UPDATE journal_entries`? How do you correct a mistake in an append-only ledger?

---

## DAY 4 — Transfer Engine, Withdrawals and Row-Level Locking

**Goal:** atomic transfers and withdrawals that cannot overspend, even under concurrency.

### Concepts to teach
- Race conditions: lost update and check-then-act, shown with a timeline.
- Pessimistic (`SELECT FOR UPDATE`) vs optimistic (`@Version`) locking, and why pessimistic here.
- PostgreSQL isolation levels in practice: READ COMMITTED vs REPEATABLE READ vs SERIALIZABLE; why D14.
- Deadlocks: how they happen, how consistent lock ordering prevents them.
- Spring `@Transactional`: proxies, self-invocation pitfall, propagation, rollback rules (runtime vs checked exceptions), transaction boundaries.
- Defence in depth: the application balance check + the DB CHECK constraint.

### Tasks
1. `transaction` module:
   - `TransferRequest` / `WithdrawalRequest` records with validation (`@Positive`, max amount, `@Size` on description).
   - `TransferService.execute(...)` (`@Transactional`) per C9, steps 1, 2, 4, 6 (idempotency comes on Day 5).
   - `WithdrawalService` (debit customer, credit `SYS_PAYOUT`).
   - `TransferController` `POST /transfers`, `WithdrawalController` `POST /withdrawals`, `TransactionQueryController` `GET /transactions/{id}` (party or admin only) and `GET /accounts/{id}/transactions`.
2. 🔧 Rejections → 422 with codes, handled in two ways (C9):
   - Checks that fail **before** the posting (same account, over the limit, not the owner) are thrown, then audited by `TransferFacade` through 🔧F `AuditService.recordRejection` (`TRANSACTION_REJECTED`) after the transaction ends. Unexpected failures go through `recordFailure` (`TRANSACTION_FAILED`).
   - Rejections found **after locking** (insufficient funds, frozen/closed account) come back as `PostingOutcome.Rejected` and are audited inside the same transaction, which commits.
   - Create `TransferFacade` today; the retry loop is added on Day 5. Until Day 5, the request's `Idempotency-Key` header is required and stored on the transaction.
3. Destination validation: must exist, be ACTIVE, be INR; customer destination may belong to another user (that's a transfer); transfers to SYSTEM accounts are rejected for users.

### Tests (Testcontainers)
- Happy path transfer: balances, two journal entries, audit row.
- Insufficient funds → 422, no transaction row, balances unchanged, a rejection audit row exists.
- Transfer from an account the user doesn't own → 404.
- **Scenario B:** account with ₹10,000 (1,000,000 paise); 2 threads withdraw ₹7,000 at the same moment (`CountDownLatch` start gate, `ExecutorService`) → exactly one 201 and one 422; final balance 300,000; projection equals the journal sum.
- **Scenario B (stress):** 50 threads each withdraw ₹500 from ₹10,000 → exactly 20 succeed; balance 0; never negative.
- **Opposite-direction transfers:** 100 concurrent transfers A→B and B→A → no deadlock errors surface, total money is conserved (sum of A+B unchanged).
- Rollback test: force an exception after the journal insert (test-only hook or a spy on a downstream call) → no transaction, no entries, balances unchanged. 🔧 **And** a `TRANSACTION_FAILED` audit row exists, written by `recordFailure` in its own transaction (`AuditOnRollbackIT`).

### Acceptance criteria
- [ ] Transfers and withdrawals are atomic; no partial state is possible.
- [ ] Scenario B passes on real PostgreSQL, repeatedly (run the test class 5 times in a row).
- [ ] Locks are always taken in `id` order in a single statement.
- [ ] `docs/CONCURRENCY.md` explains the lock strategy with a timeline diagram.

### Interview focus
Walk through two concurrent ₹7,000 withdrawals step by step. Why `FOR UPDATE` and not `@Version`? Why does `@Transactional` not work on a private or self-invoked method? What isolation level and why?

---

## DAY 5 — Idempotency, Deadlocks and Failure Scenarios

**Goal:** retries can never double-post; deadlocks are retried safely; a crash mid-transfer leaves nothing behind.

### Concepts to teach
- Why networks force retries; at-least-once delivery; idempotency.
- Unique constraints as a concurrency primitive; how `INSERT ... ON CONFLICT` waits on an uncommitted conflicting insert.
- Request fingerprints; why the same key with a different body is a 409.
- Retry design: what's retryable (40P01, 40001), backoff, jitter, why retries must wrap the whole transaction.
- What PostgreSQL does when a client disappears mid-transaction (the backend aborts, the WAL never commits).

### Tasks
1. `V5__create_idempotency.sql` per C3.
2. `idempotency`: `IdempotencyService` implementing C7 with `JdbcClient` (`begin`, `complete`, `findExisting`; 🔧 `begin` returns `Started | Replay | Conflict`, all methods use `propagation = MANDATORY`, and a lock timeout while waiting returns 409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`); `RequestFingerprint` (canonical JSON + SHA-256); `IdempotencyKeyValidator`; `IdempotentResponse` replay with the `Idempotent-Replayed: true` header.
3. Apply it to `POST /transfers`, `/withdrawals`, `/admin/deposits` (and reversals on Day 6). A missing header → 400.
4. `TransferFacade` (non-transactional) with a bounded retry on `CannotAcquireLockException`/`PessimisticLockingFailureException`/SQLSTATE 40P01/40001: 3 attempts, exponential backoff with jitter; metrics counter `ledgercore.transfer.retries`.
5. 🔧 ~~Scheduled cleanup of expired idempotency records~~ **Removed.** Financial idempotency records are permanent (D17). Add a `docs/DECISIONS.md` entry explaining why, with the storage estimate.

### Tests (Testcontainers)
- **Scenario A:** the same request + same key sent 10 times sequentially → one transaction, 10 responses with the same body; 9 have `Idempotent-Replayed: true`.
- **Scenario A (concurrent):** the same request + same key from 20 threads at once → exactly one transaction and one pair of journal entries; every response is 201 with the same transaction ID.
- Same key, different amount → 409 `IDEMPOTENCY_KEY_REUSED`.
- Same key used by two different users → both succeed (key scope is per user).
- 🔧 **Stored rejection survives:** insufficient funds → 422, and the idempotency record and the `TRANSACTION_REJECTED` audit row are both committed. A resend is replayed as 422, even after the account is funded (`StoredRejectionIT`).
- 🔧 **Retry long after the original** (`IdempotencyDurabilityIT`):
  - Post a transfer. As the superuser with `SET session_replication_role = replica`, backdate the record's `created_at` by 25 hours, then by 30 days. Resend the same key each time → replayed 201, same transaction ID, still one transaction.
  - A raw `DELETE FROM idempotency_records` as `ledgercore_app` → `42501`.
- 🔧 **Last-line guard:** delete the record as the superuser (simulating an operator mistake) and resend → 409 from `UNIQUE (initiated_by_user_id, idempotency_key)` on `transactions`; still one posting.
- 🔧 **In-progress wait:** hold transaction #1 open with a test latch, then send #2 with the same key and `lock_timeout` set to 1 s → 409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`. After #1 commits, #3 replays.
- 🔧 **Record integrity:** a raw insert left `IN_PROGRESS` at COMMIT → `LC007`; updating a `COMPLETED` record fails.
- Duplicate guard is database-level: a raw-SQL second insert of the same `(user_id, key)` fails with a unique violation.
- Deadlock retry: provoke a deadlock (two raw JDBC transactions locking in opposite order) to show PostgreSQL detects it; unit-test the facade's retry policy with Mockito (count attempts, stop at 3, no retry on business exceptions).
- **Scenario C (application failure):** open a raw JDBC connection, begin, insert a transaction + one debit leg + balance update, then kill the session with `pg_terminate_backend(pid)` from a second connection (simulates the app dying before commit) → no transaction row, no entries, balance unchanged. Also document a manual demo: `docker kill` the backend during a k6 run, then run a balance check.

### Acceptance criteria
- [ ] Scenarios A and C pass on real PostgreSQL.
- [ ] Concurrent same-key requests produce exactly one posting.
- [ ] Idempotency correctness does not depend on Redis or on any in-memory state.
- [ ] 🔧 Idempotency records are never expired or deleted; a retry at any later time replays the original result.
- [ ] Retries are bounded, logged and measured.
- [ ] `docs/CONCURRENCY.md` and `docs/FAILURE_ANALYSIS.md` updated.

### Interview focus
What happens when two identical requests arrive at the same millisecond? Why store business rejections in the idempotency record? Why can't the retry loop be inside `@Transactional`? What does PostgreSQL do if your app crashes mid-transfer?

---

## DAY 6 — Reversals, Audit Trail and Balance Verification

**Goal:** corrections without editing history, a full admin audit trail, and an automated report proving balances match the journal.

### Concepts to teach
- Reversal accounting: mirror entries, partial vs full reversal (we do full only — document).
- Audit trails: who did what, when, from where.
- Projections vs source of truth (event-sourcing idea in one paragraph); why projections drift and how to detect it.
- Writing efficient verification SQL (GROUP BY, FILTER, full-table scans and their cost).
- Scheduled jobs in Spring and why a job must be safe to run twice.

### Tasks
1. Reversal: `ReversalService` + `POST /admin/transactions/{id}/reversal` (idempotent, reason required). Posts a `REVERSAL` with mirror legs and `reverses_transaction_id`. Rules: cannot reverse a reversal; cannot reverse twice (UNIQUE → 409); fails 422 if a customer account lacks funds. Audited with the reason. 🔧 The service builds the reversal as (source = original destination, destination = original source, same amount). 🔧F The service checks first and returns 422 `CANNOT_REVERSE_REVERSAL`, 409 `ALREADY_REVERSED` or 422 `ACCOUNT_NOT_ACTIVE`. PostgreSQL enforces the same rules as a backstop:
   - `LC004` → 422 `LEDGER_RULE_VIOLATION`, logged at ERROR;
   - `23505` → 409 `ALREADY_REVERSED`. This is the *normal* path when two admins reverse at the same time;
   - `LC009` → 422 `ACCOUNT_NOT_ACTIVE`.
   Reversing a transaction whose accounts are now FROZEN or CLOSED is rejected; an admin reactivates the account first (both actions audited).
2. Audit everything administrative, 🔧F using the standard actions from C3: deposits and reversals (`TRANSACTION_POSTED`), account status changes (`ACCOUNT_STATUS_CHANGED`), balance-check runs (`BALANCE_CHECK_RUN`), (Day 7) reconciliation uploads (`RECONCILIATION_UPLOADED`), (Day 8) risk reviews (`RISK_EVENT_REVIEWED`). Add `GET /admin/audit-logs`.
3. `V6__create_balance_check_runs.sql`.
4. `BalanceVerificationService` 🔧 (all reads run in one `@Transactional(readOnly = true, isolation = REPEATABLE_READ)` snapshot, so postings committed during the check can't create false discrepancies; the `balance_check_runs` row is written afterwards in a separate short transaction):
   - Per account: `computed = SUM(credit) − SUM(debit)` from journal_entries vs `accounts.balance_paise`.
   - Global: sum of all projected balances must be 0; sum of all journal debits = credits.
   - Per transaction: count of transactions whose legs don't balance (should be 0 — proves the triggers worked).
   - Persist a `balance_check_runs` row with discrepancies.
5. `@Scheduled` nightly run (cron configurable, disabled in tests) + `POST /admin/balance-checks` + list/detail endpoints.
6. Micrometer gauge `ledgercore.balance.discrepancies` from the last run.

### Tests (Testcontainers)
- Reverse a transfer → balances restored; original untouched; reversal links to the original.
- Reverse twice → 409; reverse a reversal → 422; reverse when the destination has spent the money → 422, nothing posted.
- Balance check on a clean ledger → 0 discrepancies, global sum 0.
- 🔧 **Drift detection:** the app role can no longer corrupt a projection, so the test simulates a superuser bypass: `SET session_replication_role = replica; UPDATE accounts SET balance_paise = balance_paise + 1 WHERE id = ...` → the check reports exactly that account with difference 1.
- 🔧 **No false positives:** run a balance check while 20 threads post transfers → 0 discrepancies (`BalanceCheckSnapshotIT`).
- 🔧 **Incorrect reversals rejected by PostgreSQL** (raw SQL, admin initiator; `ReversalIntegrityIT`):
  - a REVERSAL with the same direction as the original, a different amount, or a different account pair → `LC004`;
  - a REVERSAL of a REVERSAL → `LC004`;
  - a second reversal of the same original → `23505`;
  - two admins reversing at the same time → exactly one succeeds.
- Non-admin cannot run checks or reversals → 403.
- Every admin action produces an audit row (assert on action + actor).

### Acceptance criteria
- [ ] Corrections happen only through reversals; history is never edited.
- [ ] Balance verification detects injected drift and reports it persistently.
- [ ] All admin actions are audited.
- [ ] `docs/` updated (DATABASE, API, FAILURE_ANALYSIS).

### Interview focus
How do you fix a wrong transfer in your system? How would you know if a balance was wrong? Why is the sum of all balances zero? What does your audit log record?

---

## DAY 7 — Settlement Reconciliation

**Goal:** upload an external settlement CSV and get a precise, persistent, retry-safe discrepancy report.

### Concepts to teach
- What settlement and reconciliation are in real payment systems (bank/processor files vs internal ledger).
- Matching strategies: exact key match on reference, then amount comparison.
- The 5 discrepancy types and what each means operationally.
- Safe CSV parsing (validation, size limits, CSV injection when exporting, never trusting input).
- Retry safety: file hash uniqueness; one DB transaction per batch.

### CSV format (document in `docs/API.md`)
```
external_id,transaction_reference,amount_paise,currency,settled_at
EXT-0001,TXN-20261213-AB12CD,150000,INR,2026-12-13T10:15:00Z
```

### Matching rules
| Result | Condition |
|---|---|
| MATCHED | 🔧 reference is a **settleable** internal transaction, amounts equal, first occurrence in the file, never matched in an earlier batch |
| AMOUNT_MISMATCH | reference exists, amounts differ (store both amounts) |
| DUPLICATE | the same reference (or the same external_id) appears again in the file, 🔧 or was already MATCHED in an earlier batch (details name that batch) |
| UNEXPECTED | the reference does not exist internally, 🔧 or refers to an internal-only TRANSFER (details say which) |
| MISSING | 🔧 an internal **settleable** transaction inside `[periodStart, periodEnd)`, not already MATCHED in an earlier batch, does not appear in the file |
| INVALID | the row fails validation (bad amount, wrong currency, malformed date, missing column) |

🔧 **Settleable transactions:** only money that crosses the platform boundary has an external settlement record. Those are the transactions whose source or destination is a SYSTEM account: DEPOSIT, WITHDRAWAL, and the REVERSAL of either. Customer-to-customer TRANSFERs, and their reversals, never leave the ledger. They are never expected in the file and never reported as MISSING.

### Tasks
1. `V7__create_reconciliation.sql` per C3.
2. Parser (a small hand-written parser or Apache Commons CSV — justify the choice; a new dependency needs approval). Limits: max file size (e.g. 5 MB), max rows (e.g. 100,000), required header. 🔧 Enforced as follows:
   - **Size:** `spring.servlet.multipart.max-file-size=5MB`, `max-request-size=6MB`; `MaxUploadSizeExceededException` → 413.
   - **Encoding and length:** strict UTF-8 (`CodingErrorAction.REPORT`, invalid bytes → 400); max line length 1,000 characters; row count checked while streaming (stop at 100,001 → 400).
   - **File-level problems** (missing or wrong header, bad encoding, too many rows, unterminated quote) → 400, and no batch is created.
   - **Row-level problems** (wrong column count, an amount that's non-digit, ≤ 0 or over 18 digits, non-INR, bad timestamp, empty reference) → that row becomes `INVALID`; the rest are processed.
   - **CSV injection:** values starting with `=`, `+`, `-` or `@` are stored as-is, but prefixed with `'` in any CSV export.
3. `ReconciliationService.process(file, periodStart, periodEnd, admin)`:
   - SHA-256 of the file; if the hash already exists → 409 with the existing batch ID (retry-safe).
   - One DB transaction: create the batch, parse, match in bulk (load the internal transactions for the period + referenced IDs in one query, not N+1), insert items with batch inserts, update counters, mark COMPLETED.
   - Any unexpected failure → the whole batch rolls back, so a retry starts clean.
   - 🔧 Already-MATCHED transactions are excluded from MISSING, and rows that hit an earlier match become DUPLICATE. The partial unique indexes (C3) keep this true under concurrency: if two overlapping files are processed at once, the second batch's insert waits, then fails with `23505`. Its whole transaction rolls back and the API returns 409 `RECONCILIATION_CONFLICT`. Re-uploading that file classifies the overlap as DUPLICATE.
   - Audit `RECONCILIATION_UPLOADED`.
4. Endpoints from C8.
5. Test fixtures: CSV files under `src/test/resources/reconciliation/`.

### Tests (Testcontainers)
- **Scenario F:** create 5 internal 🔧 settleable transactions (deposits/withdrawals); upload a CSV with 2 correct rows, 1 amount mismatch, 1 duplicate row, 1 unknown reference, 1 invalid row, and omit 2 internal transactions → counts exactly: matched 2, mismatch 1, duplicate 1, unexpected 1, invalid 1, missing 2.
- Uploading the same file twice → 409, no second batch.
- 🔧 **Cross-file duplicates:** upload file 1 (matches TXN-A), then a different file 2 (different hash) that also contains TXN-A → TXN-A is DUPLICATE in batch 2 and not MISSING; only one MATCHED item exists for TXN-A across all batches.
- 🔧 **Concurrent overlapping uploads:** two different files with the same external record, processed in parallel → exactly one MATCHED item; the other request gets 409 and leaves no batch.
- 🔧 A row referencing an internal TRANSFER → UNEXPECTED; internal TRANSFERs in the period are never MISSING.
- 🔧 A 6 MB upload → 413; invalid UTF-8 → 400; 100,001 rows → 400. No batch row in any of these cases.
- An empty file / wrong header → 400; a non-admin → 403.
- Transactions outside the period are never reported as missing.
- Parser unit tests (quoted fields, extra whitespace, negative amounts, non-INR).

### Acceptance criteria
- [ ] Scenario F passes with exact counts.
- [ ] Re-uploading is safe; failures leave no partial batch.
- [ ] Matching runs with a bounded number of queries (no N+1).
- [ ] Items are queryable by result type for the dashboard.

### Interview focus
What is reconciliation and why do payment companies need it? How did you make it retry-safe? How do you detect "missing" records? What if the file has a million rows?

---

## DAY 8 — Risk Engine, Redis Rate Limiting and Caching

**Goal:** explainable risk flags that admins can review, plus Redis used strictly for rate limiting and non-financial caching.

### Concepts to teach
- Velocity rules and sliding vs fixed windows.
- Why rule-based (explainable) before ML.
- 🔧 Why `@TransactionalEventListener(AFTER_COMMIT)` can lose events in a crash; the transactional outbox pattern; at-least-once processing with an idempotent consumer; `FOR UPDATE SKIP LOCKED`.
- Redis basics: INCR, EXPIRE, TTL. 🔧 Why two separate commands aren't atomic and how a Lua script fixes that; `X-Forwarded-For` spoofing and trusted proxies. Why rate limiting tolerates approximation but ledgers don't.
- Cache invalidation and why we don't cache balances.

### Rules (thresholds in `application.yml` via `@ConfigurationProperties` + `@Validated`)
| Code | Rule | Default |
|---|---|---|
| `VELOCITY_TXN` | more than N outgoing transactions by a user within W minutes | 10 in 5 min |
| `FREQUENT_WITHDRAWALS` | more than N withdrawals by a user within W minutes | 5 in 60 min |
| `LARGE_AMOUNT` | a single transaction ≥ threshold | ₹2,00,000 (20,000,000 paise) |
| `REPEATED_FAILURES` | more than N `TRANSACTION_REJECTED` audit rows for a user within W minutes | 3 in 10 min |

Each event stores `reason` like *"7 withdrawals in 60 minutes exceeds the limit of 5"* and `details` JSON with observed vs threshold values. Avoid flooding: don't create a duplicate OPEN event for the same rule + user within the same window.

### Tasks
1. `V8__create_risk_events.sql` 🔧 (creates `outbox_events` first, then `risk_events` with `source_outbox_event_id`; grants per C6.6).
2. `risk`: `RiskRule` interface (one method: evaluate a context → optional finding) — a justified, minimal abstraction because rules are genuinely interchangeable; one class per rule; `RiskEngine` that runs all rules; `RiskProperties`; `RiskEventService` 🔧 (inserts with `ON CONFLICT (source_outbox_event_id, rule_code) DO NOTHING`).
   🔧 **An outbox instead of an after-commit listener** (C12):
   - `OutboxService.enqueue(...)` is called inside the posting/rejection transactions. Add the calls to `TransferService`, `WithdrawalService`, deposit, reversal and 🔧F `AuditService.recordRejection` (not `recordFailure`: system errors aren't risk inputs).
   - `OutboxPoller`: `@Scheduled`, `FOR UPDATE SKIP LOCKED`, exponential backoff, `FAILED` after max attempts.
   - Rules evaluate their windows relative to the event's `occurredAt`, not `now()`.
3. Admin endpoints: list/filter risk events, review (REVIEWED/DISMISSED with a note; audited).
4. 🔧 Redis rate limiting: a `RateLimitFilter` using the **atomic Lua script** from C13 (`redis/rate_limit.lua`, run via `RedisScript`), with no separate INCR/EXPIRE calls.
   - Limits: login per client IP (10/min), money-moving endpoints per user (60/min).
   - 429 with `Retry-After` taken from the returned TTL.
   - Trusted-proxy configuration per C13.
   - 🔧F Register the filter with `addFilterAfter(rateLimitFilter, BearerTokenAuthenticationFilter.class)` and disable its automatic servlet registration (C13).
   - If Redis is down: money endpoints fail open; login uses the in-process fallback limiter; WARN log and metric `ledgercore.ratelimit.redis_unavailable`; Redis timeout 200 ms.
5. Redis caching: `@Cacheable` for `GET /admin/overview` only (TTL 15–30 s). **Never** cache balances, idempotency or anything used for a financial decision. Write this rule in `docs/ARCHITECTURE.md`.

### Tests
- Each rule: Testcontainers test that crosses the threshold → exactly one event with the correct reason; below the threshold → none.
- 🔧 A rule exception doesn't roll back or fail the transfer. The outbox event stays PENDING with `attempts = 1`, a future `next_attempt_at` and `last_error` set; after max attempts it becomes FAILED (`OutboxRetryIT`).
- 🔧 **Risk events survive a crash** (`OutboxRecoveryIT`):
  - With the poller disabled (`ledgercore.outbox.enabled=false`), post a large transfer and commit. This simulates a crash right after commit: nothing in memory survives. Expect a PENDING outbox row and no risk event yet.
  - Run the poller once, as on restart → one `LARGE_AMOUNT` event and the outbox row PROCESSED.
  - Run it again → still one event.
  - A test hook that throws after the risk-event insert but before the PROCESSED update → both rolled back; the next run processes the event once.
- 🔧 **No duplicate processing:** 200 PENDING events and 4 poller threads in parallel → every event PROCESSED exactly once (`OutboxConcurrencyIT`).
- 🔧F **Batch size:** 120 due events, `batch-size = 50` → one `poll()` processes exactly 50; three runs drain the queue (proves the loop with `LIMIT 1`).
- 🔧F **FAILED needs recovery:** a rule that always throws → after `max-attempts` the event is FAILED and further polls leave it, and its risk events, untouched. Run the C12 requeue SQL as the owner, fix the rule (test switch) → the next poll processes it once.
- 🔧F **Rejections only:** a `TRANSACTION_FAILED` audit row creates no outbox event; a `TRANSACTION_REJECTED` row does.
- Thresholds load from properties (override in a test).
- Rate limiting with a Redis Testcontainer: the 11th login in a minute → 429 🔧 with `Retry-After`.
- 🔧 **Expiry always set** (`RateLimiterIT`):
  - after the first hit, `TTL key` is between 1 and window + 5;
  - after 200 concurrent hits, the count is exactly 200 and the TTL is still set;
  - a pre-existing key created with `SET key 7` (no TTL) gets a TTL on the next hit.
- 🔧F **Filter ordering** (`RateLimitFilterOrderIT`, real Redis Testcontainer):
  - user A's 61st transfer in a minute → 429, while user B's first transfer still succeeds (the key comes from the principal);
  - each request increments the Redis counter by exactly 1 (the filter isn't also registered as a servlet filter);
  - an unauthenticated POST `/transfers` → 401, not 429, and the counter is unchanged;
  - an expired token → 401 and isn't counted.
- 🔧 **Spoofed IP:** `X-Forwarded-For: 1.2.3.4` from an untrusted address is limited by the real remote address; the same header from a trusted proxy address is honoured (MockMvc with `remoteAddr` set).
- **Redis down** (stop the container or point at a dead port): transfers still succeed and stay correct. 🔧 Login is still limited by the in-process fallback (11th attempt → 429), and the unavailable metric increments.
- Admin review updates status and writes an audit row; a USER → 403.

### Acceptance criteria
- [ ] All 4 rules work, are explained in stored events, and use configurable thresholds.
- [ ] Risk evaluation can never corrupt or block a posting.
- [ ] 🔧F Every committed posting or rejection is durably recorded in the outbox, even across a crash. It's evaluated once processing succeeds, with no duplicate risk events. FAILED events are visible and evaluated only after the documented requeue.
- [ ] 🔧F Per-user rate limits use the authenticated principal; the filter runs once per request, after JWT authentication.
- [ ] 🔧 Rate-limit keys always carry a TTL (atomic script); the client IP can't be spoofed through untrusted headers.
- [ ] Redis is used only for rate limiting and the overview cache; the system stays financially correct with Redis down (proven by a test).

### Interview focus
Why evaluate risk after commit? How would you make a rule blocking? What happens to your system if Redis dies? Why not cache balances?

---

## DAY 9 — Administrative Dashboard (React + TypeScript)

**Goal:** a clean, professional dashboard showing real data from every backend module.

### Concepts to teach
- Vite + React + TypeScript project layout; typing API responses.
- 🔧 Auth in an SPA: the access token is kept **in memory only** (React context; never `localStorage` or `sessionStorage`), so reloading the page requires logging in again. That's acceptable for an admin console with 15-minute tokens.
  - In-memory storage reduces XSS risk but doesn't remove it: a script running in the page can still use the token. That's why the dashboard also ships a strict Content-Security-Policy and never uses `dangerouslySetInnerHTML`.
  - httpOnly-cookie auth is the stronger alternative but needs CSRF protection; it's out of scope for v1.
  - Attach the token to requests; handle 401.
- Server state with TanStack Query (caching, loading/error states, pagination) — justify it or use plain `fetch` + hooks if the team prefers fewer dependencies.
- Formatting money from paise safely (integer → `₹1,23,456.78` with `Intl.NumberFormat('en-IN')`, no float maths on stored values: divide only for display).
- CORS and why the backend must allow the dashboard origin.

### Pages
1. **Login** (admin only; non-admins see "Admin access required").
2. **Overview** — total accounts, users, transaction volume (today / all time), transactions today, open risk events, last balance check status.
3. **Accounts** — table with filters (status/type), balance, owner; detail view with recent transactions; freeze/unfreeze action.
4. **Transactions** — paginated, filter by type/date/account; detail page with **debit and credit journal entries**, status, reference, the reversal link, and a "Reverse" action (with a confirm dialog and a reason).
5. **Risk Events** — filter by status/rule; detail with reason + observed values; Review/Dismiss with a note.
6. **Reconciliation** — upload a CSV (period pickers), batch list with counts, batch detail with items filtered by result.
7. **Balance Checks** — run now, history, discrepancy details.
8. **Audit Log** — paginated table.

### Tasks
- `frontend/` with Vite React TS, React Router, an API client module with typed functions, an auth context, route guards, reusable `DataTable`, `Money`, `StatusBadge` components. Plain CSS or a light component library (justify; no heavy animation).
- Environment: `VITE_API_BASE_URL`.
- 🔧 On any 401, drop the token and send the user to login.
- 🔧 nginx (Day 10) serves the dashboard with `Content-Security-Policy: default-src 'self'; connect-src 'self' <API origin>; script-src 'self'; object-src 'none'; frame-ancestors 'none'`, plus `X-Content-Type-Options: nosniff` and `Referrer-Policy: no-referrer`.
- Backend: confirm CORS config and any missing admin read endpoints.
- Seed script (backend `local` profile or a SQL/HTTP script in `scripts/`) that creates demo users, accounts, deposits, transfers, a reversal and a risk event — through the API, never by bypassing the ledger.

### Tests
- `npm run build` with no TypeScript errors; ESLint passes.
- Vitest + React Testing Library: `Money` formatting (paise → rupees, large values, zero), the route guard redirects, one page rendering with a mocked API. 🔧 `TokenStorage.test.ts` asserts the auth module never writes to `localStorage` or `sessionStorage`.
- Manual end-to-end checklist in `docs/TESTING.md` (login → deposit → transfer → view journal entries → reverse → run balance check → upload CSV → review risk event), with real observations recorded.

### Acceptance criteria
- [ ] Every page shows live backend data; no hardcoded demo numbers in the UI.
- [ ] Journal entries for a transaction are visible with debit/credit columns.
- [ ] Admin actions work from the UI and appear in the audit log.
- [ ] Build, lint and tests pass.

### Interview focus
How does the dashboard authenticate? Why avoid float maths for money in the UI? How do you handle an expired token?

---

## DAY 10 — Load Tests, CI/CD, Docker, EC2, Monitoring and Documentation

**Goal:** a measured, deployed, documented system with honest results.

### Concepts to teach
- Load testing vs concurrency testing; k6 VUs, scenarios, thresholds, checks.
- Latency percentiles (p50, p95) vs averages; throughput; error rate.
- Hot rows (system accounts) and their effect on throughput; possible mitigations (document only, don't build: sharded system accounts, batched settlement postings).
- Multi-stage Docker builds, non-root containers, health checks.
- CI pipelines: build, test with Testcontainers on GitHub runners (Docker available on `ubuntu-latest`), caching Maven.
- Actuator + Micrometer + Prometheus endpoint; which business metrics matter.
- EC2 basics: security groups, SSH keys, environment files, backups.

### Tasks
1. **Backend Dockerfile** (multi-stage: Maven build → JRE 21 slim runtime, non-root user, `HEALTHCHECK`), backend service added to `docker-compose.yml` (`depends_on` with health conditions), optional frontend container (nginx serving the build).
2. **Metrics:** counters/timers — `ledgercore.postings` (by type), `ledgercore.postings.rejected` (by reason), `ledgercore.idempotency.replays`, `ledgercore.idempotency.conflicts`, `ledgercore.transfer.retries`, `ledgercore.balance.discrepancies` (gauge), `ledgercore.risk.events` (by rule), 🔧 `ledgercore.outbox.pending` and `ledgercore.outbox.failed` (gauges), `ledgercore.ratelimit.redis_unavailable`. Expose `/actuator/prometheus` (protect or restrict in prod).
3. **k6 scripts** in `load-tests/` (each with setup that creates users/accounts via the API, and an end-of-run verification step that calls the balance check):
   - `idempotent-requests.js` — 10,000 requests reusing a small set of keys → expect exactly one posting per key.
   - `concurrent-withdrawals.js` — 1,000 concurrent withdrawal attempts against limited balances → expect 0 overspending. 🔧 Also record in BENCHMARKS.md the effect of the `SYS_PAYOUT` hot row (all withdrawals run one at a time on it).
   - `transfers.js` — 50,000 simulated transfers among many accounts.
   - `balance-reads.js` — concurrent balance retrieval.
   - `reconciliation.js` — upload generated large CSVs.
   - Thresholds: error rate, p95 latency (set after a first baseline run, not invented beforehand).
4. **Record actual results** in `docs/BENCHMARKS.md`: machine specs, data size, command, the k6 summary, successful transactions, duplicates prevented, ledger imbalance count (from the balance check), overspending incidents, TPS, p50, p95, error rate. **Only numbers from real runs.** If a target wasn't reached, say so and explain why.
5. **GitHub Actions** `.github/workflows/ci.yml`: on push/PR → checkout, set up Java 21 (Temurin) with Maven cache, `./mvnw -B verify` (Testcontainers), frontend `npm ci && npm run lint && npm test && npm run build`, build the Docker image. Optional manual-dispatch deploy job (SSH to EC2) using GitHub Secrets — never secrets in the repo.
6. **EC2 deployment** guide + scripts: instance size (e.g. t3.small/t3.medium; note free-tier limits), security group (22 from your IP only, 80/443 public, 5432/6379 **never** public), install Docker + Compose plugin, copy `.env` securely, `docker compose up -d`, verify health. 🔧 An nginx reverse proxy is **required**. It serves the dashboard with the Day 9 CSP headers and forwards `/api` to the backend. Only nginx's address goes in `LEDGERCORE_TRUSTED_PROXIES`, and the backend port isn't published. HTTPS with Let's Encrypt is optional; document it if not done.
7. **Backup and restore:** `pg_dump` script (cron on EC2) + tested restore procedure into a fresh container, followed by a balance check to prove integrity. 🔧 Restore into a database where `01-roles.sh` has already created both roles, so ownership, grants, `SECURITY DEFINER` functions and triggers come back intact. Rerun `GrantMatrixIT`-equivalent checks (SQL in DEPLOYMENT.md) after restoring. Document the actual restore test.
8. **Documentation:** complete `README.md` (overview, architecture diagram, features, tech stack, quick start, env vars, migrations, local dev, testing commands, deployment, health checks, backup/restore, known limitations, disclaimer) and finalise every file in `docs/`, including `INTERVIEW_NOTES.md` (consolidated Q&A from all days).
9. Final full review against Part B: every module, rule and scenario mapped to code + tests in a **requirements traceability table** in `PROGRESS.md`.

### Commands
```bash
docker compose up -d --build
k6 run load-tests/transfers.js -e BASE_URL=http://localhost:8080
./mvnw -B verify
```

### Acceptance criteria
- [ ] `docker compose up` brings up the full stack from a clean machine using only `.env`.
- [ ] CI is green on GitHub, including Testcontainers tests.
- [ ] All 5 k6 workloads executed; real results recorded; post-run balance checks show 0 imbalance and 0 overspending (or honest explanations).
- [ ] App deployed on EC2 and reachable; health check UP; DB/Redis ports not public.
- [ ] Backup and restore performed and documented.
- [ ] Traceability table shows every requirement → implementation → test.
- [ ] README includes the "educational prototype, not a certified payment system" disclaimer.

### Interview focus
How did you load test it and what did you find? What's your p95 and why? What's the bottleneck? How is it deployed? How would you scale it?

---

# PART E — TESTING, FAILURE SCENARIOS AND PERFORMANCE

## E1. Failure Scenario Matrix

| Scenario | Expected | Day | Proof (test class, suggested names) |
|---|---|---|---|
| A — Duplicate requests (same key) | Exactly one posting | 5 | `IdempotencyIT` |
| B — Concurrent withdrawals | No overspending, balance ≥ 0 | 4 | `ConcurrentWithdrawalIT` |
| C — Application failure mid-transfer | Full rollback, no partial debit/credit | 5 | `CrashRecoveryIT` |
| D — Unbalanced posting | Rejected by PostgreSQL | 3 | `LedgerInvariantIT` |
| E — Modify/delete posted entry | Rejected by PostgreSQL | 3 | `JournalImmutabilityIT` |
| F — Settlement mismatch | All discrepancies identified | 7 | `ReconciliationIT` |
| G — Unauthorized access | Denied (401/403/404) | 2 | `AuthorizationIT` |
| 🔧 H — Balanced but semantically invalid posting | Rejected by PostgreSQL | 3 | `LedgerSemanticsIT`, `LedgerAccountMappingIT` |
| 🔧 I — Direct balance tampering | Rejected (`42501` / `LC006`) | 3 | `BalanceProtectionIT` |
| 🔧 J — Retry long after the original request | Original result replayed, no new posting | 5 | `IdempotencyDurabilityIT` |
| 🔧 K — Crash after commit, before risk evaluation | Risk event still created, exactly once | 8 | `OutboxRecoveryIT` |
| 🔧 L — Rate-limit key without expiry / Redis outage | TTL always set; login still limited | 8 | `RateLimiterIT` |
| 🔧 M — Overlapping settlement files | No double match | 7 | `ReconciliationDuplicatesIT` |
| 🔧F N — Posting against a FROZEN or CLOSED account outside the service | Rejected by PostgreSQL (`LC009`) | 3 | `AccountStatusDbIT` |
| 🔧F O — App role creating SYSTEM accounts, ADMIN users or foreign-owner accounts | Rejected (`42501` / `LC008`) | 2–3 | `AccountIntegrityIT` |

## E2. Testing Rules
- Use JUnit 5, Mockito, Spring Boot Test, Testcontainers (PostgreSQL, Redis), k6.
- **Never use Mockito-only tests to claim database locking, rollback or constraint correctness.** Mockito is for pure logic (retry policy, rule calculations, fingerprinting, parsers).
- Naming: `*Test` = unit (Surefire), `*IT` = integration (Failsafe), both run in `./mvnw verify`.
- Concurrency tests use a start gate (`CountDownLatch`) so threads really collide, and are run repeatedly.
- After every financial integration test, assert the invariants: projection = journal sum for the involved accounts, and the transaction balances.

## E3. Performance Targets (targets, not assumed results)
| Workload | Target size |
|---|---|
| Repeated idempotent requests | 10,000 |
| Concurrent withdrawal attempts | 1,000 |
| Simulated transfers | 50,000 |
| Concurrent balance retrieval | sustained concurrent reads |
| Settlement reconciliation | large CSV batches |

Measure: successful transactions, duplicate postings prevented, ledger imbalance count, overspending incidents, throughput (TPS), p50 latency, p95 latency, error rate. **Record actual results only. Never invent numbers or claim tests passed without running them.**

---

# PART F — DEPLOYMENT, DOCUMENTATION AND DEVOPS

Implement: Dockerfile; Docker Compose with PostgreSQL, Redis and backend containers; environment-based configuration; GitHub Actions CI with automated tests; AWS EC2 deployment; Swagger/OpenAPI; Spring Boot Actuator; Micrometer metrics.

Document: application setup; environment variables; database migrations; local development; testing commands; deployment procedure; health checks; database backup and restoration.

**Disclaimer (must appear in README):** LedgerCore is an educational portfolio prototype. It is not a certified banking or payment-processing system, has no real banking integration, and makes no claim of regulatory compliance or security certification.

---

# PART G — PROGRESS TRACKING TEMPLATE

On Day 1, create `PROGRESS.md` in the repo root with this content and keep it updated at the end of every day:

```markdown
# LedgerCore — Progress

## Versions
- Java: 
- Spring Boot: 
- PostgreSQL image: 
- Redis image: 
- springdoc-openapi: 
- Testcontainers: 
- Node / React / TypeScript: 

## Day Status
| Day | Theme | Status | Date completed | Test evidence |
|---|---|---|---|---|
| 1 | Architecture & foundation | ⬜ Not started | | |
| 2 | Auth & accounts | ⬜ | | |
| 3 | Ledger & immutable journal | ⬜ | | |
| 4 | Transfers & locking | ⬜ | | |
| 5 | Idempotency & failures | ⬜ | | |
| 6 | Reversals, audit, balance checks | ⬜ | | |
| 7 | Reconciliation | ⬜ | | |
| 8 | Risk engine & Redis | ⬜ | | |
| 9 | Dashboard | ⬜ | | |
| 10 | Load tests, CI/CD, deploy, docs | ⬜ | | |

Status legend: ⬜ Not started · 🟨 In progress · ✅ Complete (all acceptance criteria met with evidence)

## Completed Features
- 

## Pending / Carried Over
- 

## Known Limitations
- No refresh tokens / token revocation (v1); a disabled user's token stays valid until it expires (15 min default).
- 🔧 A database superuser can disable triggers (`session_replication_role`) and bypass every rule. The app never connects as a superuser, and the balance check detects the drift this would cause.
- 🔧F Account status (FROZEN/CLOSED) is enforced by the application after locking **and** by the C6.1 trigger. Reversals on a frozen account need reactivation first.
- 🔧F The database can't verify *which* end user made a request: identity columns are asserted by the application from the JWT, and checked only for structural validity (C6.3a).
- 🔧F `ledgercore_owner` is trusted. The balance guard catches its mistakes but can't stop it, and the application process holds its password for Flyway and the admin bootstrap.
- 🔧F FAILED outbox events produce no risk evaluation until manually requeued.
- 🔧 `SYS_FUNDING` / `SYS_PAYOUT` are hot rows: deposits and withdrawals run one at a time on them.
- 🔧 Idempotency records and processed outbox rows grow forever (no deletion, by design); archiving is a future manual process.
- 🔧 The in-process login fallback limiter is per instance only.
- INR only.
- Full reversals only (no partial reversals).
- Risk engine flags only; it does not block.
- 🔧 The dashboard token lives in memory: a reload requires logging in again, and XSS in the page could still use the token while it's open.

## Decisions Log (summary — details in docs/DECISIONS.md)
| Date | Decision | Reason |
|---|---|---|

## Test Results (actual)
| Date | Command | Result | Notes |
|---|---|---|---|

## Requirements Traceability (completed on Day 10)
| Requirement | Implementation (class / migration) | Test |
|---|---|---|
```

---

# PART H — COPY-PASTE PROMPTS

Use these exactly. The assistant reads this file and `PROGRESS.md` every time.

| Prompt | What it does |
|---|---|
| `Make Day 1` | Architecture review, decision approval, design docs, project foundation |
| `Make Day 2` | Authentication and accounts |
| `Make Day 3` | Double-entry ledger, DB triggers, immutable journal |
| `Make Day 4` | Transfers, withdrawals, row-level locking, concurrency tests |
| `Make Day 5` | Idempotency, deadlock retries, crash scenario |
| `Make Day 6` | Reversals, audit trail, balance verification |
| `Make Day 7` | Settlement reconciliation |
| `Make Day 8` | Risk engine, Redis rate limiting and caching |
| `Make Day 9` | React + TypeScript admin dashboard |
| `Make Day 10` | k6, Docker, GitHub Actions, EC2, monitoring, final docs |
| `Continue Day N` | Resume an unfinished day where it stopped |
| `Status` | Summarise `PROGRESS.md`: done, pending, blockers |
| `Verify Day N` | Re-check Day N's acceptance criteria and run its tests |
| `Explain <topic>` | Teach a concept from the project in interview-ready depth |
| `Interview prep Day N` | 10 interview questions with model answers for that day |

**Full form of a day prompt (if a short prompt isn't enough):**

> Read `LEDGERCORE_MASTER_PLAN.md` and `PROGRESS.md`. Execute **Day N** following Part A exactly: check prerequisites, teach the concepts first, implement only Day N's scope with complete file paths and runnable code, write and run the tests, fix failures, verify every acceptance criterion with evidence, update `PROGRESS.md` and the docs, then give the commit message and 5 interview questions with answers. Don't move to Day N+1.

---

# PART I — TECHNICAL REVIEW: PROBLEMS, CORRECTIONS, LIMITATIONS, NEW TESTS, CHANGE LOG 🔧

> **If a day has already been implemented:** never edit its applied migration. Put the corrections in a new migration: for example, `V3_1__ledger_semantics_and_balance_trigger.sql` (drop the old functions/triggers, create the new ones, then run a one-off verification query) and `V5_1__durable_idempotency.sql` (drop `expires_at`, add the constraints and triggers). Then delete the cleanup job from the code.

## I1. Problems Found

| # | Problem | Classification |
|---|---|---|
| P0 | Found while running the plan's SQL on PostgreSQL 16: the original `ledger_assert_balanced()` read `NEW.transaction_id` inside a `CASE`, and PL/pgSQL evaluates that field even for a `transactions` row. **Every commit would have failed with `42703`.** | **Genuine correctness bug** (fixed in C6.4 with `IF`) |
| P1 | The posting invariant only checked "≥ 2 legs, debits = credits". Balanced but wrong postings were accepted: extra legs, wrong accounts, wrong directions, leg amounts ≠ transaction amount, invalid account types per transaction type, non-mirroring reversals. | **Genuine correctness problem** |
| P2 | `accounts.balance_paise` was updated by application code; any code path or direct SQL with UPDATE rights could change a balance without a journal entry. | **Genuine correctness/security problem** |
| P3 | Idempotency records expired and were deleted after 24 h, so a delayed retry could post a second time. | **Genuine correctness problem** (duplicate payments) |
| P4 | Risk evaluation ran in `@TransactionalEventListener(AFTER_COMMIT)`; a crash after commit lost it silently. | **Genuine reliability problem** |
| P5 | Rate limiter ran INCR and EXPIRE as separate commands, so a key could be left without expiry. `X-Forwarded-For` handling was unspecified (IP spoofing). Fail-open also applied to login. | **Genuine correctness/security problem** |
| A1 | Reversal-of-reversal was blocked only in the application; a second reversal was already blocked by UNIQUE. | Genuine (defence in depth missing) |
| A2 | No validation that reversal legs mirror the original. | Genuine |
| A3 | `recordInNewTransaction` with `@Transactional(REQUIRES_NEW)` breaks if self-invoked, and holds two pooled connections when called inside the main transaction. | Genuine (latent bug) |
| A4 | C9 stored the 422 in the idempotency record inside the transaction, while D9 implied rejections were thrown and rolled back. A thrown rejection would erase the stored response. | Genuine (inconsistency causing a correctness bug) |
| A5 | Database role separation was optional; append-only triggers alone don't stop a privileged connection. | Genuine security problem |
| A6 | Every deposit/withdrawal locks `SYS_FUNDING`/`SYS_PAYOUT`. | **Design limitation** (correct but serialised) — document, measure on Day 10 |
| A7 | Reconciliation "settleable" types were left undecided; internal TRANSFERs never have an external settlement, so they'd be falsely reported as MISSING. | Genuine correctness problem |
| A8 | Duplicate external records were detected only within one file. Overlapping or re-exported files (different hash) could match the same transaction twice. | Genuine correctness problem |
| A9 | Upload limits were "e.g." only; file-level vs row-level errors were undefined; no 413 handling. | Genuine (robustness/security) |
| A10 | JWT has no refresh or revocation; a disabled user stays authorised until expiry. | **Design limitation** — default TTL reduced to 15 min, documented |
| A11 | Dashboard token stored in sessionStorage (XSS-readable); no CSP. | Genuine security weakness (minor) |
| A12 | Balance verification at READ COMMITTED across several queries could report false discrepancies during concurrent postings. No lock wait cap. | Genuine correctness problem / optional improvement (lock timeout) |
| A13 | Inconsistencies: (a) C7 cleanup vs durability; (b) D9 vs C9 rejection handling; (c) generic `legs` list in `PostingRequest` vs strict DB rules; (d) Day 3 and Day 6 tests depended on direct `UPDATE accounts SET balance_paise`; (e) Day 3 deposit "without idempotency" vs the new NOT NULL `transactions.idempotency_key`; (f) `@ServiceConnection` would run the app as superuser in tests, hiding privilege bugs. | Genuine (inconsistencies) |

## I2. Corrections Made

| # | Correction | Where |
|---|---|---|
| P1 | Uniform rule: exactly 2 legs, DEBIT on `source` and CREDIT on `destination`, both equal to `amount_paise`. Per-type account, initiator and currency rules, plus the reversal mirror, enforced by the `BEFORE INSERT` trigger `ledger_validate_transaction`. Leg validation trigger `ledger_validate_entry` + `UNIQUE (transaction_id, direction)`. Deferred check tightened to exactly 2 legs = amount. `PostingRequest` no longer accepts arbitrary legs. | C3, C4, C6.1, C6.2, C6.4, Day 3 |
| P2 | Balance maintained by the `SECURITY DEFINER` trigger `ledger_apply_entry_to_balance` on journal insert. App role has no UPDATE on `balance_paise`. Guard trigger `ledger_guard_balance_column` (inserts must be 0; updates only at trigger depth ≥ 2). CHECK kept. App code no longer updates balances; `Account` entity maps the balance read-only. | D7, C3, C4, C6.3, C6.6, Day 2–3 |
| P3 | `expires_at` and the cleanup job removed. No DELETE grant, plus DELETE/TRUNCATE triggers. COMPLETED records immutable. Deferred trigger forbids committed `IN_PROGRESS`. `UNIQUE transaction_id`. `transactions.idempotency_key` + `UNIQUE (initiated_by_user_id, idempotency_key)` as a permanent guard. Lock-timeout wait → 409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`. | D17, C3, C7, Day 5 |
| P4 | Transactional outbox (`outbox_events`), enqueued in the posting transaction. Poller with `FOR UPDATE SKIP LOCKED`, per-event transactions, exponential backoff, FAILED after 10 attempts. Idempotent consumer via `UNIQUE (source_outbox_event_id, rule_code)`. Rules use the event time. | D10, C3, C12, Day 8 |
| P5 | Atomic Lua script (INCR + TTL repair). Window index in the key. Tomcat `RemoteIpValve` with an explicit trusted-proxy regex. Fail open for money endpoints; in-process fallback for login; 200 ms Redis timeout + 30 s skip; metric. | C10, C11, C13, Day 8 |
| A1/A2 | Enforced in `ledger_validate_transaction` (`LC004`); concurrent double reversal → `23505` → 409. | C6.1, Day 6 |
| A3/A4 | Business rejections after locking returned as `PostingOutcome.Rejected` and committed with the 422 record + audit row. Failures before posting, and unexpected failures, are audited after the transaction ends via `TransactionTemplate(REQUIRES_NEW)`. | D9, C4, C9, Day 3–4 |
| A5 | Mandatory owner/app roles, init script, grant matrix, Flyway owner credentials, Testcontainers wiring. | D16, C1, C6.6, C11, Day 1 |
| A6 | Explicit id-ordered locking kept (it also prevents trigger-order deadlocks); contention documented and measured. | C5, Day 10 |
| A7 | Settleable = touches a SYSTEM account (DEPOSIT, WITHDRAWAL, their reversals). TRANSFER references → UNEXPECTED; TRANSFERs are never MISSING. | Day 7 |
| A8 | Partial unique indexes on `matched_transaction_id` and `external_id` WHERE `result = 'MATCHED'`. Earlier matches → DUPLICATE and excluded from MISSING. Concurrent overlap → 409 `RECONCILIATION_CONFLICT`. | C3, Day 7 |
| A9 | Multipart limits (5 MB / 6 MB → 413), strict UTF-8, line and row caps, file-level 400 vs row-level INVALID, CSV-export formula escaping. | Day 7 |
| A10 | Default TTL 15 min (max 60); limitation documented. | D12, C11, Part G |
| A11 | Token in memory only; CSP and security headers from nginx; no `dangerouslySetInnerHTML`. | Day 9, Day 10 |
| A12 | Balance check reads in one `REPEATABLE READ` read-only snapshot, then writes the run in a separate transaction. `lock_timeout = 5s` via Hikari, mapped to 503/409. | C5, Day 6 |
| A13 | Each inconsistency resolved in the sections above. Day 2/3/6 tests rewritten to use the app role or a superuser with `session_replication_role = replica`. | Days 1, 2, 3, 5, 6 |

## I3. Remaining Known Limitations

The full list is in Part G. In short:
- No JWT refresh or revocation.
- A superuser can bypass triggers; drift from that is detected, not prevented.
- ~~Account status is enforced by the application, not the database.~~ 🔧F Superseded: also enforced by PostgreSQL (Part J).
- System accounts are hot rows.
- Idempotency and outbox tables grow without deletion.
- The login fallback limiter is per instance.
- INR only; full reversals only; risk engine flags only.
- The in-memory dashboard token still faces XSS risk while the page is open.

This remains an educational prototype: no production-readiness, compliance or certification claims.

## I4. New Tests Added

All tests that check database guarantees use real PostgreSQL through Testcontainers.

| Test (suggested class) | Proves | Day |
|---|---|---|
| `LedgerSemanticsIT` | Third leg → 23505; 50 + 50 on a transaction of 100 → LC005; leg on an unrelated account → LC005; swapped directions → LC005 | 3 |
| `LedgerAccountMappingIT` | DEPOSIT from a customer or from SYS_PAYOUT, WITHDRAWAL to a customer, TRANSFER into SYS_FUNDING, TRANSFER by a non-owner, DEPOSIT by a USER → LC004 | 3 |
| `BalanceProtectionIT` | App role `UPDATE balance_paise` → 42501; superuser direct update → LC006; insert with non-zero balance → LC006; overdraft via raw legs → 23514; balance = journal sum after postings | 2–3 |
| `GrantMatrixIT` | App role privileges match C6.6 exactly; `SELECT current_user` = `ledgercore_app` | 1, 3 |
| `ReversalIntegrityIT` | Wrong direction, wrong amount, wrong account pair, reversal of a reversal → LC004; second reversal → 23505; concurrent reversals → one succeeds | 6 |
| `AuditOnRollbackIT` | Unexpected failure after legs are inserted → no transaction or balance change, but a `TRANSACTION_FAILED` audit row exists | 4 |
| `StoredRejectionIT` | Insufficient funds → the 422 record and audit row are committed; replay returns 422 after funding | 5 |
| `IdempotencyDurabilityIT` | Retry after a backdated 25 h / 30 d → replay, one transaction; app-role DELETE → 42501; record deleted by superuser → 409 from `transactions` UNIQUE | 5 |
| `IdempotencyConcurrencyIT` | 20 concurrent same-key requests → exactly one transaction; in-progress wait past lock timeout → 409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`; same key with a different payload → 409 | 5 |
| `IdempotencyRecordIntegrityIT` | Committed `IN_PROGRESS` → LC007; updating a COMPLETED record fails | 5 |
| `BalanceCheckSnapshotIT` | Check during 20 concurrent transfers → 0 false discrepancies; injected drift (superuser + replica) detected | 6 |
| `ReconciliationDuplicatesIT` | Cross-file duplicate → DUPLICATE, not double MATCHED; concurrent overlapping uploads → one MATCHED, other 409; TRANSFER reference → UNEXPECTED; 413 / 400 cases | 7 |
| `OutboxRecoveryIT` | Commit with poller disabled → PENDING row; poller run → exactly one risk event; rerun → no duplicate; crash between risk insert and mark → reprocessed once | 8 |
| `OutboxConcurrencyIT` | 200 events, 4 pollers → each processed once | 8 |
| `OutboxRetryIT` | Failing rule → attempts, backoff, `last_error`; FAILED after max attempts; posting unaffected | 8 |
| `RateLimiterIT` (Redis Testcontainer) | TTL always set; 200 concurrent hits → count 200 with TTL; legacy key without TTL gets one; spoofed `X-Forwarded-For` ignored from untrusted address; Redis down → login fallback 429, transfers succeed | 8 |
| `TokenStorage.test.ts` (Vitest) | Auth module never touches `localStorage` / `sessionStorage` | 9 |

## I5. Change Log by Section

| Section | Change | Why |
|---|---|---|
| Header, TOC | Revision note; Part I added | Traceability |
| C1 | `docker/postgres-init/01-roles.sh`; `common/outbox/` package | Role separation (A5); outbox (P4). No new module. |
| C2 | D7, D9, D10, D12 revised; D16, D17 added | P2, A3/A4, P4, A10, A5, P3 |
| C3 | `accounts` balance protection note; `transactions.idempotency_key` + UNIQUE; semantic-rules note; `journal_entries` UNIQUE (transaction_id, direction); `idempotency_records` durable (no `expires_at`, new constraints); `reconciliation_items` partial unique indexes; `risk_events.source_outbox_event_id` + UNIQUE; new `outbox_events`; migration notes | P1, P2, P3, P4, A8 |
| C4 | `PostingRequest` without arbitrary legs; `PostingOutcome`; balance UPDATE step removed; read-only balance mapping in `Account` | P1, P2, A4 |
| C5 | System accounts must stay in the explicit lock set; `lock_timeout`; contention limitation | P2 (trigger lock order), A6, A12 |
| C6 | Rewritten as C6.1–C6.6: semantic trigger, leg trigger, balance trigger + guard, exact-2-legs deferred check, unchanged append-only triggers, mandatory roles and grants, Testcontainers wiring | P1, P2, A1, A2, A5, A13f |
| C7 | Rejection commit path; in-progress 409; no expiry/deletion; failure table | P3, A4 |
| C8 | New status codes: 409 in-progress / reconciliation conflict, 413, 503 lock timeout | P3, A9, A12 |
| C9 | Flow rewritten with results instead of exceptions, outbox enqueue, post-transaction failure audit | A3, A4, P4 |
| C10 | Rate-limiting bullet replaced (atomic script, trusted proxies, outage policy) | P5 |
| C11 | Owner/app DB credentials; JWT TTL 15; trusted proxies; outbox flag | A5, A10, P5, P4 |
| C12, C13 | New: outbox design; rate-limiter design | P4, P5 |
| Day 1 | Roles init + two sets of credentials; `@DynamicPropertySource` instead of `@ServiceConnection`; acceptance item | A5, A13f |
| Day 2 | Grants in migrations; read-only balance mapping; balance test uses the app role | P2, A13d |
| Day 3 | Tasks updated (triggers, mandatory roles, derived legs, outcome, `recordFailure`, deposit key); Scenario D adjusted; new semantic, mapping and balance-protection tests | P1, P2, A3, A13 |
| Day 4 | Rejection handling split (thrown vs returned); audit-on-rollback test | A3, A4 |
| Day 5 | `begin` result types; cleanup job removed; durability, last-line-guard, in-progress, LC007, stored-rejection tests | P3, A4 |
| Day 6 | Reversal enforced by DB; REPEATABLE READ snapshot; drift test via superuser; reversal-integrity and no-false-positive tests | A1, A2, A12, A13d |
| Day 7 | Settleable rule; matching table updated; upload limits and error classes; cross-batch protection; new tests | A7, A8, A9 |
| Day 8 | Outbox replaces the listener; Lua limiter; trusted proxies; outage policy; new tests and acceptance items | P4, P5 |
| Day 9 | In-memory token; CSP and headers; storage test | A11 |
| Day 10 | Outbox and limiter metrics; hot-row measurement; nginx required as trusted proxy; restore keeps roles and grants | A6, P5, A11 |
| Part E | Scenarios H–M added | New guarantees need named proofs |
| Part G | Known limitations updated | I3 |

## I7. Design Verification Performed During This Review

These checks validate the **SQL and Lua in this document**. They are not the project's test suite, which still has to be written and run on Days 1–10.

**Environment:** PostgreSQL 16.15 and Redis, both local. The C6.1–C6.5 trigger SQL and the C7 idempotency SQL were extracted from this file and executed unchanged, with `ledgercore_owner` / `ledgercore_app` roles created by the C6.6 init-script SQL.

| Check | Observed |
|---|---|
| Valid DEPOSIT, TRANSFER, WITHDRAWAL, REVERSAL | Committed; projection = journal sum for every account; global sum 0 |
| Credit 90 on 100 / 50 + 50 on 100 / leg on unrelated account / swapped directions | `LC005` |
| Debit-only or zero-leg transaction | `LC001` at COMMIT |
| Third leg | `23505` |
| Six invalid account-mapping cases | `LC004` |
| Reversal with wrong direction, wrong amount or USER initiator; reversal of a reversal | `LC004` |
| Second reversal of the same original | `23505` |
| Reversal that would overdraw the original destination | `23514` (→ 422) |
| App role `UPDATE balance_paise` / superuser `UPDATE balance_paise` / insert with balance 500 | `42501` / `LC006` / `LC006` |
| App role status update and `SELECT ... FOR UPDATE` | Allowed |
| Raw legs overdrawing a customer | `23514` |
| UPDATE / DELETE / TRUNCATE on journal and transactions | `42501` (app role), `LC003` (superuser) |
| Balanced pair appended to a committed transaction | `LC002` |
| Reused `(initiated_by_user_id, idempotency_key)` on `transactions` | `23505` |
| Idempotency: commit while IN_PROGRESS / update COMPLETED / app DELETE / superuser DELETE | `LC007` / `LC003` / `42501` / `LC003` |
| Same key retried after a record backdated 30 days | `ON CONFLICT` → no new row; existing COMPLETED record found |
| Concurrent same key | #2 waited about 1.5 s for #1, then saw the COMPLETED record; with `lock_timeout = 1s` → `55P03` |
| Outbox: enqueue twice / failure backoff / reprocessing | 1 row / attempts = 1, next try in 2 s / 1 risk event (`ON CONFLICT` held) |
| `FOR UPDATE SKIP LOCKED` with a row held by poller 1 | Poller 2 skipped it without waiting |
| Two batches matching the same transaction concurrently | Second waited, then `23505` |
| Redis Lua: first hit / legacy key without TTL / 200 concurrent hits | count 1, TTL 65 / TTL repaired to 65 / count 200, TTL 65 |

**Bug found and fixed by this run (P0):** the original deferred-trigger function failed on every commit with `42703`; C6.4 now uses `IF` instead of `CASE`.

**Not verified here:** the Java/Spring code, `application.yml`, Testcontainers wiring, the Docker init-script mounting, and the k6/CI setup. These are exercised by the day-by-day tests.

## I6. Preservation Confirmation

- **Project name and concept:** LedgerCore, double-entry payments ledger and risk engine. Unchanged.
- **Technology stack:** Java 21, Spring Boot, JPA/Hibernate, Spring Security + JWT, Maven, PostgreSQL, Flyway, Redis (caching and rate limiting only), JUnit 5, Mockito, Testcontainers, k6, Docker, Compose, EC2, GitHub Actions, springdoc, Actuator, Micrometer, React + TypeScript. Unchanged. No new technologies; the outbox is a PostgreSQL table and the Lua script runs on the existing Redis.
- **Architecture:** modular monolith with the same 10 modules. No microservices, Kafka or Kubernetes.
- **Features and APIs:** all preserved. The only API additions are new error codes (409 `IDEMPOTENCY_REQUEST_IN_PROGRESS`, 409 `RECONCILIATION_CONFLICT`, 413, 503 `LOCK_TIMEOUT`) and a `failedOutboxEvents` field in the existing admin overview.
- **Folder structure:** preserved, plus one init-script folder (`docker/postgres-init/`) and one sub-package (`common/outbox/`), both required by the corrections.
- **10-day schedule:** preserved. Every correction sits in the day that already owned that area. Role setup moved to Day 1 because Day 2's migrations already need grants.
- **No invented results:** no performance numbers or test results are claimed. All results must still come from real runs, recorded in `PROGRESS.md` and `docs/BENCHMARKS.md`.

---

# PART J — 🔧F FINAL REVIEW: CORRECTIONS AND CHANGE LOG

> **Applying this to a project that's already started:** never edit an applied migration. Add, for example:
> - `V3_2__account_status_and_integrity.sql`: replace `ledger_validate_transaction`, add `ledger_guard_account_integrity` and its trigger, set the `type` default, and swap the full `INSERT` grants on `users`/`accounts` for column-level grants (`REVOKE INSERT ... ; GRANT INSERT (...) ...`).
> - `V4_1__audit_action_check.sql`: rename existing action values with `UPDATE` as the superuser with `session_replication_role = replica` (the table is append-only), then add the CHECK.

## J1. Findings and Corrections

| # | Reported issue | Finding | Correction | Sections |
|---|---|---|---|---|
| 1 | Init script uses `:"DBNAME"` without passing it | **Not a bug as reported.** psql sets `DBNAME` automatically on every connection; running the original script made `ledgercore_owner` the database owner. **Real problems found in the same script:** role names were hard-coded while `.env` made them configurable, and the owner's `CREATE` on `public` relied on PG15+ defaults. | `db_name`, `owner_role` and `app_role` passed explicitly with `-v`; identifiers interpolated with `:"var"`; explicit `GRANT USAGE, CREATE` to the owner; fail-fast password checks; executable-bit note; compose `environment` and volume snippet. | C6.6 |
| 2 | Guard claims to prove the update came from the journal trigger | Correct: `pg_trigger_depth() >= 2` only proves the update ran inside *some* trigger. | Comment and wording fixed. New "Protection boundary": privileges stop the app role; the guard only catches owner mistakes; the owner is trusted; a superuser bypasses everything; drift is detected by the balance check. | C2 D7, C6.3 |
| 3 | No ACTIVE check in the database | Correct. | C6.1 locks both accounts in id order (`FOR NO KEY UPDATE`, a no-op on the app path) and raises `LC009` unless both are ACTIVE, for all types, matching the app rule. The app check stays and still returns the stored 422. | C5, C6 table, C6.1, Day 3, Day 6 |
| 4 | Outbox: "50 per run" vs `LIMIT 1`; FAILED wording | Correct: the loop wasn't specified. | Java loop: up to `batch-size` iterations, one event per `TransactionTemplate` transaction, claim with `LIMIT 1 ... SKIP LOCKED`, failures recorded in a second transaction. Requeue SQL. Precise guarantee: events are durably recorded; evaluated once processing succeeds; FAILED events aren't evaluated until requeued. | C2 D10, C12, Day 8 |
| 5 | Filter order for per-user limits | Correct: unspecified, and Boot would also register the filter a second time as a servlet filter. | `addFilterAfter(rateLimitFilter, BearerTokenAuthenticationFilter.class)`; `FilterRegistrationBean.setEnabled(false)`; principal = `JwtAuthenticationToken#getName()`; unauthenticated or invalid-token requests aren't counted. | C13, Day 8 |
| 6 | `TRANSFER_REJECTED` vs `TRANSFER_FAILED` | Correct: `recordFailure` was used for both rejections and failures; names covered transfers only. | Renamed to `TRANSACTION_POSTED` / `TRANSACTION_REJECTED` / `TRANSACTION_FAILED` (covering transfers, withdrawals, deposits and reversals). Split `recordRejection` from `recordFailure`. One standard action table, an `AuditAction` enum, and a DB `CHECK`. Only `TRANSACTION_REJECTED` feeds risk and the outbox. | C2 D9, C3, C9, C12, Days 3–6, 8, Part I |
| 7 | App role can create SYSTEM or foreign-owner accounts | Correct, and the same gap existed for **ADMIN users** (full INSERT on `users`). That made the database's "deposits/reversals need an ADMIN initiator" rule weaker than it looked. | Column-level INSERT grants on `accounts` and `users`; `type` default `CUSTOMER`; trigger `ledger_guard_account_integrity` (`LC008`); `insertable = false` mappings; admin bootstrap through owner credentials; SYSTEM status change → 422 in the app and `LC008` in the database. A trust-boundary note explains what the database can't know. | C3, C6.3a, C6.6, C10, Day 2, Day 3 |
| 8 | Whole-document consistency | See J2. | | |

## J2. Other Inconsistencies Fixed in the Re-check

| Inconsistency | Fix |
|---|---|
| The C6 error table mapped `LC004` to a specific code (`CANNOT_REVERSE_REVERSAL`), which the translator can't know | `LC004` → 422 `LEDGER_RULE_VIOLATION` (logged at ERROR); services return the specific codes first |
| The trigger's status lock wasn't explained against the C5 lock-order rules | C5 note: the trigger locks in id order and is a no-op under the service's `FOR UPDATE` |
| Day 2 PATCH status could target SYSTEM accounts | 422 `SYSTEM_ACCOUNT_IMMUTABLE` in the service; `LC008` in the database |
| Day 6 audit list had no action names | Mapped to the standard actions |
| Day 8 enqueued outbox events from `recordFailure` (system errors) | Only `recordRejection` enqueues |
| Part G and Part I said account status wasn't enforced in the database | Updated (Part I line struck through as superseded) |
| `docker-compose.yml` never passed the role passwords to the postgres container | Compose snippet added to C6.6 |

## J3. New or Changed Tests

`AccountStatusDbIT`, `AccountIntegrityIT`, `AuditActionContractIT` (Day 3); bootstrap, column-grant and SYSTEM-status tests (Day 2); `RateLimitFilterOrderIT`, batch-size, FAILED-recovery and rejections-only outbox tests (Day 8); `AuditOnRollbackIT` / `StoredRejectionIT` now assert `TRANSACTION_FAILED` / `TRANSACTION_REJECTED`; Part E scenarios N and O.

## J4. Verification Performed During This Review

These checks validate the **SQL and shell script in this document**. They are not the project's test suite. **Environment:** PostgreSQL 16.15, local. Docker Hub isn't reachable from the review workspace, so the official image couldn't be run. Instead, `01-roles.sh` was executed with `bash` and the image's environment variables (`POSTGRES_USER`, `POSTGRES_DB`), which is what the entrypoint does. The schema was rebuilt from this document's SQL: the init script, all C6.1–C6.5 and C6.3a blocks, the C6.6 grants and the C7 idempotency triggers. Table definitions were transcribed from C3.

| Check | Observed |
|---|---|
| Original script with `:"DBNAME"` | Ran without error; database owner became `ledgercore_owner` (so not a bug) |
| Final script, custom role names `lc_own` / `lc_app` | Database owned by `lc_own`; both roles NOSUPERUSER / NOCREATEDB; owner has CREATE on `public`, app and PUBLIC don't; app has USAGE |
| Password containing a quote and a space (SCRAM auth on TCP) | Correct password accepted; wrong password rejected |
| Missing `LEDGERCORE_DB_APP_PASSWORD` | Script exits 1 before creating anything |
| Full earlier scenario suite (semantic legs, account mappings, reversals, balance protection, append-only, late legs, drift simulation) | Same results as Part I7. One expected change: an app-role INSERT naming `balance_paise` now fails earlier with `42501` (column grant); a superuser's still fails with `LC006` |
| DEPOSIT / TRANSFER / WITHDRAWAL / REVERSAL touching FROZEN, and TRANSFER into CLOSED | `LC009` each; after reactivation the reversal commits |
| Open posting on K2, then a freeze of K2 | Freeze waited about 1.5 s until the posting committed |
| Open freeze of K2, then a posting on K2 | Posting waited about 1.5 s, then `LC009` |
| App path: `FOR UPDATE` in id order, then posting | Commits (the trigger's lock doesn't conflict) |
| 40 concurrent raw postings in opposite directions, no application locks | 40 committed, 0 deadlocks, total balance conserved |
| App INSERT naming `type`, `status` or `balance_paise` | `42501` |
| App INSERT with only the granted columns | Row is CUSTOMER, ACTIVE, balance 0, `allow_negative` false, no system code |
| Customer account for an ADMIN, a disabled user or an unknown user | `LC008` |
| App freezes `SYS_FUNDING` / superuser creates a SYSTEM account | `LC008` / `LC008`; the table owner can change SYSTEM status |
| App INSERT user naming `role` or `enabled` / with granted columns | `42501` / created as USER, enabled |
| Owner credentials insert an ADMIN and an `ADMIN_BOOTSTRAPPED` audit row | Committed |
| Audit action `TRANSACTION_REJECTED` / old name `TRANSFER_REJECTED` | Accepted / `23514`. The CHECK values equal the C3 table's 8 actions |
| C12 claim SQL (as written), 120 due events, simulated poller loop of 50 claims per run, one per transaction | Runs processed 50, 50, 20 |
| C12 failure SQL applied 10 times | FAILED, attempts = 10; not claimable |
| C12 requeue SQL as the owner | PENDING, attempts 0, `last_error` NULL; claimable again |
| C7 idempotency triggers on the rebuilt schema | Commit while IN_PROGRESS `LC007`; COMPLETED update `LC003`; app DELETE `42501` |

**Not executed:** any Java/Spring code: the `OutboxPoller` class itself (only its SQL, driven by a shell loop), `RateLimitFilter` and its filter-chain ordering, `AdminBootstrapRunner`, the entity mappings, `application.yml`, Testcontainers wiring, the compose file inside Docker, k6 and CI. These are covered by the day-by-day tests listed in J3 and Part I.

## J5. Preservation Confirmation

Architecture (modular monolith, same 10 modules), technology stack, features, APIs, folder structure and the 10-day schedule are unchanged. No new tables, services, infrastructure or dependencies were added. The only additions are:
- a trigger function (`ledger_guard_account_integrity`);
- two SQLSTATEs (`LC008`, `LC009`) and API error codes (`LEDGER_RULE_VIOLATION`, `ACCOUNT_NOT_ACTIVE`, `SYSTEM_ACCOUNT_IMMUTABLE`);
- a CHECK on `audit_logs.action`;
- column-level grants;
- the `recordRejection` method.

No performance numbers or project test results are claimed.

---

*End of master plan (final revision).*


