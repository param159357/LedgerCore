# LedgerCore — Architecture

## Style: modular monolith

One Spring Boot application and one PostgreSQL database, split internally into modules with clear boundaries. No microservices, Kafka or Kubernetes.

**Why a monolith fits:** every money movement must change several rows atomically (transaction, two journal legs, two balances, the idempotency record, the audit row, the outbox event). Inside one database that is a single ACID transaction. Split across services, the same guarantee would need sagas, compensations and distributed tracing, which adds risk and complexity with no benefit at this scale. Module boundaries still keep the code organised, and a module could be extracted later if there were a real reason.

## Modules

```mermaid
flowchart LR
    subgraph API["HTTP layer (controllers, DTOs, validation)"]
        AUTHC[auth]
        ACCC[account]
        TXC[transaction]
        RECC[reconciliation]
        RISKC[risk]
    end

    subgraph CORE["Domain services"]
        USER[user]
        ACC[account]
        TX[transaction<br/>transfers · withdrawals · deposits · reversals]
        LEDGER[ledger<br/>LedgerPostingService · balance verification]
        IDEM[idempotency]
        AUDIT[audit]
        REC[reconciliation]
        RISK[risk engine]
    end

    COMMON[common<br/>errors · Money · config · outbox]

    AUTHC --> USER
    ACCC --> ACC
    TXC --> TX
    TX --> IDEM
    TX --> LEDGER
    TX --> AUDIT
    RECC --> REC --> LEDGER
    RISKC --> RISK
    RISK -. polls .-> COMMON
    LEDGER --> PG[(PostgreSQL<br/>source of truth)]
    IDEM --> PG
    AUDIT --> PG
    REC --> PG
    ACC --> PG
    USER --> PG
    RISK --> PG
    RISK -. rate limit / cache .-> REDIS[(Redis)]
    AUTHC -. rate limit .-> REDIS
```

| Module | Responsibility | Day |
|---|---|---|
| `common` | `GlobalExceptionHandler` (ProblemDetail), base exceptions, `Money`, security config, later the outbox | 1 (outbox: 8) |
| `auth` | register, login, JWT issuing and validation | 2 |
| `user` | user entity, repository, service | 2 |
| `account` | customer accounts, status changes, balance reads | 2 |
| `ledger` | `LedgerPostingService` (the **only** writer of transactions/journal), balance verification | 3, 6 |
| `audit` | append-only audit trail | 3 |
| `transaction` | transfers, withdrawals, deposits, reversals (facade + transactional service) | 4–6 |
| `idempotency` | `Idempotency-Key` handling, stored responses | 5 |
| `reconciliation` | CSV settlement upload and matching | 7 |
| `risk` | rule-based risk events from the outbox | 8 |

Layering inside a module: `controller → service → repository`. Controllers do HTTP only; business rules live in services; repositories only talk to the database. No generic `BaseService<T>` hierarchies.

## Request flow (target, money-moving request)

```mermaid
sequenceDiagram
    participant C as Client
    participant F as Security filters (JWT, rate limit)
    participant Ctl as Controller
    participant Fa as Facade (retry on deadlock)
    participant S as Service (@Transactional)
    participant DB as PostgreSQL

    C->>F: POST /api/v1/transfers + Idempotency-Key + JWT
    F->>Ctl: authenticated principal (user id from JWT, never from the body)
    Ctl->>Fa: validated DTO
    Fa->>S: execute (whole DB transaction)
    S->>DB: INSERT idempotency_records ... ON CONFLICT DO NOTHING
    S->>DB: SELECT accounts ... ORDER BY id FOR UPDATE
    S->>DB: INSERT transaction + 2 journal legs (triggers validate, update balances)
    S->>DB: complete idempotency record, audit row, outbox event
    DB-->>S: COMMIT (deferred triggers check legs and idempotency)
    S-->>Ctl: result
    Ctl-->>C: 201 / 422 / replayed response
```

On Day 1 only the outer shell exists: the security chain allows `/actuator/health`, Swagger and `/error`, and denies everything else (replaced on Day 2).

## PostgreSQL vs Redis responsibilities

| Concern | PostgreSQL | Redis |
|---|---|---|
| Balances, journal, transactions | ✅ source of truth | ❌ never |
| Locking for transfers | ✅ `SELECT … FOR UPDATE` | ❌ no distributed locks |
| Idempotency | ✅ unique constraints, stored responses | ❌ |
| Ledger invariants | ✅ triggers, CHECKs, deferred constraint triggers | ❌ |
| Audit, reconciliation, risk events, outbox | ✅ | ❌ |
| Rate limiting | ❌ | ✅ atomic Lua counter (Day 8) |
| Caching read-only data | ❌ | ✅ (Day 8) |

**Rule:** if Redis disappeared, the ledger would stay 100 % correct. Only rate limiting and caching degrade (money endpoints fail open; login falls back to an in-process limiter).

**Why PostgreSQL, not Redis, for money:** Redis has no multi-row ACID transactions with rollback, no foreign keys, CHECK constraints or triggers, and by default it can lose acknowledged writes on a crash. PostgreSQL gives durable commits (WAL), row locks, and constraints enforced no matter which code path writes.

## Database access roles

```mermaid
flowchart LR
    APP[Spring Boot app<br/>HikariCP pool] -- ledgercore_app<br/>SELECT/INSERT + column grants --> DB[(ledgercore DB)]
    FW[Flyway at startup] -- ledgercore_owner<br/>owns schema --> DB
    INIT[01-roles.sh<br/>first start only] -- postgres superuser --> DB
```

## Configuration

- Base `application.yml` reads everything from environment variables; secrets have no defaults, so a missing DB password fails startup.
- The `local` profile reads the repo-root `.env`, points to `localhost`, and enables Swagger UI.
- `open-in-view: false`, `ddl-auto: validate`, `lock_timeout = 5s` on every pooled connection.
- Actuator exposes `health, info, metrics, prometheus`; only `health` is reachable without authentication.
