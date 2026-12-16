# LedgerCore

**A double-entry payments ledger and risk engine**, built as a modular-monolith Spring Boot service on PostgreSQL.

> **Disclaimer:** LedgerCore is an educational portfolio prototype. It is not a certified banking or payment-processing system, has no real banking integration, and makes no claim of regulatory compliance or security certification.

The master plan is [`LEDGERCORE_MASTER_PLAN_FINAL.md`](LEDGERCORE_MASTER_PLAN_FINAL.md); progress is tracked in [`PROGRESS.md`](PROGRESS.md); design docs are in [`docs/`](docs/).

## Status

Day 3 of 10: double-entry ledger and immutable journal. Users register and log in (BCrypt + HS256 JWT) and open INR accounts; admins fund them through `POST /api/v1/admin/deposits`. Every posting is two journal legs that PostgreSQL itself validates (exactly two balanced legs, correct accounts per type, ACTIVE accounts only), the balance projection is maintained by a database trigger, and `transactions`, `journal_entries` and `audit_logs` are append-only. Transfers and withdrawals arrive on Day 4.

## Stack

Java 21 · Spring Boot 4.2 · Spring Data JPA / Hibernate · Spring Security (JWT from Day 2) · PostgreSQL 16 · Flyway · Redis (caching and rate limiting only) · JUnit · Testcontainers · Docker Compose · springdoc-openapi · Actuator / Micrometer.

## Prerequisites

- JDK 21 or newer (the build targets Java 21)
- Docker Desktop (for Compose and for Testcontainers in `./mvnw verify`)
- No Maven install needed: use the wrapper `backend/mvnw` (`mvnw.cmd` on Windows)

## Setup

1. Create your local secrets file from the template and replace every `change-me` value:
   ```bash
   cp .env.example .env
   ```
   `.env` is gitignored. Never commit it.
2. Start PostgreSQL and Redis from the repo root:
   ```bash
   docker compose up -d postgres redis
   docker compose ps            # both should be "healthy"
   ```
   On the first start, `docker/postgres-init/01-roles.sh` creates the `ledgercore_owner` and `ledgercore_app` roles.
   If you change role names or passwords later, recreate the volume with `docker compose down -v` (**this deletes local data**).
3. Run the application with the `local` profile (it reads `../.env`):
   ```bash
   cd backend
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```
4. Check it:
   ```bash
   curl http://localhost:8080/actuator/health        # {"status":"UP",...}
   curl -H 'Content-Type: application/json' -d '{"email":"me@example.com","password":"correct-horse-battery","fullName":"Me"}' \
        http://localhost:8080/api/v1/auth/register    # 201
   curl -H 'Content-Type: application/json' -d '{"email":"me@example.com","password":"correct-horse-battery"}' \
        http://localhost:8080/api/v1/auth/login       # {"accessToken":"…"}
   ```
   `LEDGERCORE_JWT_SECRET` must be Base64 of at least 32 random bytes (`openssl rand -base64 32`), or startup fails.
   To get an admin, set `LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL` and `LEDGERCORE_BOOTSTRAP_ADMIN_PASSWORD` (10+ chars) before starting; it is created once, with the owner credentials.
   Swagger UI: <http://localhost:8080/swagger-ui.html> (local profile only).

## Tests

```bash
cd backend
./mvnw verify
```

- `*Test` are unit and slice tests (Surefire), `*IT` are integration tests (Failsafe) against a real `postgres:16-alpine` container started by Testcontainers. Docker must be running.
- Integration tests connect the application as `ledgercore_app` and Flyway as `ledgercore_owner`, exactly like production.

## Environment variables

See [`.env.example`](.env.example). The application fails at startup if `LEDGERCORE_DB_APP_PASSWORD` or `LEDGERCORE_DB_OWNER_PASSWORD` is missing.

| Variable | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Bootstrap superuser for the postgres image and the init script only |
| `LEDGERCORE_DB_OWNER_USER` / `_PASSWORD` | Schema owner, used by Flyway |
| `LEDGERCORE_DB_APP_USER` / `_PASSWORD` | Restricted role used by the running app |
| `SPRING_DATASOURCE_URL` | JDBC URL (the local profile uses `localhost`) |
| `REDIS_HOST`, `REDIS_PORT` | Redis connection |
| `POSTGRES_HOST_PORT`, `REDIS_HOST_PORT` | Host ports published by Compose (change if 5432/6379 are taken) |
| `LEDGERCORE_JWT_SECRET`, `LEDGERCORE_JWT_TTL_MINUTES` | HS256 key (Base64, ≥ 32 bytes, required) and token lifetime (1–60 min, default 15) |
| `LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL` / `_PASSWORD` | Optional first ADMIN, created once at startup |
| `LEDGERCORE_CORS_ALLOWED_ORIGINS` | Browser origins allowed to call `/api/**` (the dashboard) |
| others | CORS, admin bootstrap, limits, trusted proxies, outbox (later days) |

## Repository layout

```
.
├── LEDGERCORE_MASTER_PLAN_FINAL.md   single source of truth
├── PROGRESS.md                       day-by-day status and real test results
├── docker-compose.yml                postgres + redis
├── docker/postgres-init/01-roles.sh  creates owner + app DB roles
├── docs/                             ARCHITECTURE, DECISIONS, DATABASE, API, CONCURRENCY, FAILURE_ANALYSIS
└── backend/                          Spring Boot service (com.ledgercore)
    └── src/main/java/com/ledgercore
        ├── auth/       register, login, /me; security/: JWT, SecurityConfig, admin bootstrap
        ├── user/       User entity, Role
        ├── account/    accounts, ownership checks, admin account endpoints
        └── common/     errors, Money, SQL error helpers, paging, OpenAPI
```
