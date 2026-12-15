# LedgerCore — Progress

## Versions
- Java: **21** language level (`<java.version>21</java.version>`, compiled with `--release 21`). Dev machine JDK: Temurin 25.0.1. CI will use JDK 21 (Day 10).
- Spring Boot: **4.2.0** (latest stable on start.spring.io, 2026-12-14). Brings Spring Framework 7.1.0, Hibernate 7.4.15, Jackson 3.1.8, Tomcat 11.0.27, JUnit 6.1.3.
- Maven: 3.10.2 via the Maven Wrapper (`./mvnw`, wrapper 3.3.4)
- PostgreSQL image: `postgres:16-alpine` (16.15 at time of check)
- Redis image: `redis:7.4-alpine` (7.4.12)
- Flyway: 12.11.0 (+ `flyway-database-postgresql`); PostgreSQL JDBC 42.7.14
- springdoc-openapi: **3.3.0** (`springdoc-openapi-starter-webmvc-ui`, the line for Boot 4)
- Testcontainers: **2.0.5** (managed by Boot; `testcontainers-postgresql`, `testcontainers-junit-jupiter`)
- Node / React / TypeScript: — (Day 9)

**Compatibility check (B3):** Boot 4.2.0 + springdoc 3.3.0 + Testcontainers 2.0.5 compile and pass `./mvnw verify` together; the app served `/swagger-ui.html` (302 → `/swagger-ui/index.html` 200) and `/v3/api-docs` (200) on 2026-12-14.

## Day Status
| Day | Theme | Status | Date completed | Test evidence |
|---|---|---|---|---|
| 1 | Architecture & foundation | ✅ Complete | 2026-12-14 | `./mvnw verify`: 40 unit + 6 IT, 0 failures; local run health UP |
| 2 | Auth & accounts | ✅ Complete | 2026-12-15 | `./mvnw verify`: 49 unit + 52 IT, 0 failures; local run register/login/account via curl |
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
- Design decisions D1–D17 approved and recorded (`docs/DECISIONS.md`).
- Design docs: `ARCHITECTURE.md`, `DATABASE.md`, `API.md`, `CONCURRENCY.md` (first draft), `FAILURE_ANALYSIS.md`.
- Spring Boot 4.2.0 project in `backend/` (group `com.ledgercore`, artifact `ledgercore`), Maven Wrapper.
- `application.yml` from environment variables (no secret defaults), `open-in-view: false`, `ddl-auto: validate`, Flyway enabled, Actuator `health,info,metrics,prometheus`, Hikari `lock_timeout = 5s`.
- Two DB credential sets: Flyway as `ledgercore_owner`, the app as `ledgercore_app` (C6.6).
- `docker/postgres-init/01-roles.sh` creates the owner and app roles on first start.
- `docker-compose.yml` with `postgres` (named volume, healthcheck, init script mounted) and `redis` (healthcheck). `.env.example`, `.gitignore`, `.gitattributes` (LF for `.sh`).
- `local` profile: reads the repo-root `.env`, localhost URLs, Swagger UI on.
- `common`: `GlobalExceptionHandler` (ProblemDetail + `code` + `traceId` + field `errors`), `ApiException` / `BusinessRuleException` (422) / `ResourceNotFoundException` (404) / `ConflictException` (409), `Money` (paise ↔ rupees with Indian grouping, exact arithmetic), temporary `SecurityConfig` (health, Swagger, `/error` open; everything else denied).
- Test support: `IntegrationTestBase` with a singleton `postgres:16-alpine` Testcontainer running the same roles script, `@DynamicPropertySource` wiring, `appDataSource()` / `ownerDataSource()` / `superuserDataSource()`.

### Day 2
- Migrations `V1__create_users.sql`, `V2__create_accounts.sql` (C3), each ending with its C6.6 grants: column-level INSERT on `users` (no `role`/`enabled`) and `accounts` (no `type`/`system_code`/`allow_negative`/`status`/`balance_paise`); seeded `SYS_FUNDING` / `SYS_PAYOUT`; integrity trigger `ledger_guard_account_integrity` (`LC008`).
- `user`: `User` entity (`role`, `enabled` `insertable = false`), `Role`, `UserRepository`, `EmailNormalizer`.
- `auth`: register (lower-cased email, 409 on duplicate incl. the race via the unique index), login (generic 401, constant-time-ish via dummy BCrypt hash, disabled users rejected), `/me`; `JwtService` (`NimbusJwtEncoder`, HS256, `iss/sub/role/iat/exp`); `SecurityConfig` per C10 (stateless, CORS, HS256-only decoder with issuer + `sub`/`role` validation, `role` → `ROLE_*`); `JwtProperties` fail-fast (Base64, ≥ 32 bytes, TTL 1–60); `ProblemDetailSecurityHandler` (401/403 as ProblemDetail); `CurrentUser`.
- Admin bootstrap: `AdminBootstrapper` + `AdminBootstrapRunner` with owner credentials over a `SingleConnectionDataSource`, advisory lock, idempotent.
- `account`: `Account` entity mapped to the grants (+ `@Version`), `AccountRepository`, `AccountService` (create with number-collision retry in a new transaction, list mine, get mine, admin search, status change with D18 rules), `AccountAccessService.requireOwned` (404 for not-yours), `AccountController`, `AdminAccountController`.
- `common`: `SqlErrors`, `PageResponse`, `OpenApiConfig` (bearer-auth button), 409 `CONCURRENT_MODIFICATION` for optimistic-lock failures.
- Tests: `AuthIT` (14), `AccountIT` (15), `AccountDatabaseRulesIT` (10), `AdminBootstrapIT` (4), `OpenApiIT` (2), `ApplicationContextIT` (7, updated), `JwtPropertiesTest` (6), `JwtServiceTest` (3).

## Pending / Carried Over
- None from Day 1.
- **Day 3 TODOs from Day 2:** write `ACCOUNT_STATUS_CHANGED` in `AccountService.changeStatus` and `ADMIN_BOOTSTRAPPED` in `AdminBootstrapper` once `audit_logs` (V4) exists. Map `LC008` to a domain exception in `LedgerExceptionTranslator` (today the service checks first, so `LC008` only fires if the app is bypassed).
- Git: initialised on 2026-12-14 (branch `main`, public GitHub repo); `01-roles.sh` and `mvnw` committed with the executable bit.

## Known Limitations
- No refresh tokens / token revocation (v1); a disabled user's token stays valid until it expires (15 min default).
- A database superuser can disable triggers (`session_replication_role`) and bypass every rule. The app never connects as a superuser, and the balance check detects the drift this would cause.
- Account status (FROZEN/CLOSED) is enforced by the application after locking **and** by the C6.1 trigger. Reversals on a frozen account need reactivation first.
- The database can't verify *which* end user made a request: identity columns are asserted by the application from the JWT, and checked only for structural validity (C6.3a).
- `ledgercore_owner` is trusted. The balance guard catches its mistakes but can't stop it, and the application process holds its password for Flyway and the admin bootstrap.
- FAILED outbox events produce no risk evaluation until manually requeued.
- `SYS_FUNDING` / `SYS_PAYOUT` are hot rows: deposits and withdrawals run one at a time on them.
- Idempotency records and processed outbox rows grow forever (no deletion, by design); archiving is a future manual process.
- The in-process login fallback limiter is per instance only.
- INR only.
- Full reversals only (no partial reversals).
- Risk engine flags only; it does not block.
- The dashboard token lives in memory: a reload requires logging in again, and XSS in the page could still use the token while it's open.
- `/actuator/metrics` and `/actuator/prometheus` require an ADMIN token (Day 2). Prometheus scraping is decided on Day 10.
- Registration returns 409 for an existing email (required by C8), which does reveal that the email is registered. Login does not. Rate limiting (Day 8) limits harvesting.
- A closed account can't be reopened through the API (D18).
- `AdminBootstrapper` doesn't write its audit row until Day 3.
- Day 1 only: the Redis health indicator is disabled in integration tests (no Redis Testcontainer until Day 8).
- `.env` is read by Spring as a `.properties` file, so backslashes are escape characters there: `LEDGERCORE_TRUSTED_PROXIES` must be revisited on Day 8.

## Decisions Log (summary — details in docs/DECISIONS.md)
| Date | Decision | Reason |
|---|---|---|
| 2026-12-14 | D1–D17 approved as written in master plan C2 | Team approval on Day 1 |
| 2026-12-14 | Spring Boot 4.2.0, springdoc 3.3.0, Testcontainers 2.0.5 | Latest stable, verified compatible by build + local run |
| 2026-12-14 | `--release 21` on a JDK 25 dev machine | Java 21 target guaranteed by the compiler |
| 2026-12-14 | No Day 1 migration | `gen_random_uuid()` is built in on PG13+ |
| 2026-12-14 | Local profile imports `../.env` | One local secrets file for Compose and the app |
| 2026-12-15 | D18 account status lifecycle (CLOSED final, needs zero balance) | Plan gave statuses but no transitions |
| 2026-12-15 | Integrity trigger in V2; JWT secret must be Base64 ≥ 32 bytes; BCrypt 12 (4 in tests); no class-level `@Validated` on controllers | See `docs/DECISIONS.md` → Day 2 |

## Test Results (actual)
| Date | Command | Result | Notes |
|---|---|---|---|
| 2026-12-14 | `./mvnw -B verify` (in `backend/`) | ✅ BUILD SUCCESS | Surefire: 40 tests (MoneyTest 34, GlobalExceptionHandlerTest 6), 0 failures. Failsafe: ApplicationContextIT 6 tests, 0 failures, against Testcontainers `postgres:16-alpine` (Testcontainers 2.0.5, Docker Desktop 29.7.2). The one ERROR log line is the intentional 500 test. |
| 2026-12-14 | `docker compose up -d postgres redis` | ✅ both healthy | Postgres log: `running /docker-entrypoint-initdb.d/01-roles.sh`, CREATE ROLE ×2, ALTER DATABASE, REVOKE, GRANT ×2 |
| 2026-12-14 | `./mvnw spring-boot:run -Dspring-boot.run.profiles=local` | ✅ started in 7.1 s | Flyway connected to PostgreSQL 16.15 |
| 2026-12-14 | `curl localhost:8080/actuator/health` | ✅ `{"status":"UP"}` | components db, redis (7.4.12), diskSpace, ping, ssl all UP |
| 2026-12-14 | `curl /swagger-ui.html`, `/v3/api-docs`, `/api/v1/accounts` | 302→200, 200, 403 | Swagger loads; everything else denied |
| 2026-12-14 | `pg_stat_activity` on the Compose DB | only `ledgercore_app` connected | the app pool runs as the app role; neither project role is a superuser; DB owner `ledgercore_owner` |
| 2026-12-15 | `./mvnw -B verify` (first run) | ❌ 1 failure | `AccountIT.malformedIdOrPagingReturns400`: `size=101` gave 500. Cause: class-level `@Validated` turned it into `ConstraintViolationException`. Fixed by relying on Spring MVC's built-in method validation. |
| 2026-12-15 | `./mvnw -B verify` (in `backend/`) | ✅ BUILD SUCCESS | Surefire 49 (MoneyTest 34, GlobalExceptionHandlerTest 6, JwtPropertiesTest 6, JwtServiceTest 3). Failsafe 52 (AccountDatabaseRulesIT 10, AccountIT 15, ApplicationContextIT 7, AdminBootstrapIT 4, AuthIT 14, OpenApiIT 2), 0 failures, Testcontainers `postgres:16-alpine`, Docker 29.7.2. The one ERROR log line is the intentional 500 test. |
| 2026-12-15 | `spring-boot:run` (local) on a fresh Compose volume | ✅ | Flyway applied V1, V2; started in 16.7 s; health UP (db, redis) |
| 2026-12-15 | curl: register / login / me / POST accounts / wrong password / USER→admin / no token / api-docs | 201 / 200 / 200 / 201 (`LC4009305698`, INR, ACTIVE, 0) / 401 `INVALID_CREDENTIALS` / 403 / 401 / 200 | `pg_stat_activity`: app connected as `ledgercore_app` only |

## Requirements Traceability (completed on Day 10)
| Requirement | Implementation (class / migration) | Test |
|---|---|---|
