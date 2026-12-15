# Flyway migrations

| File | Day | Contents |
|---|---|---|
| `V1__create_users.sql` | 2 | `users`, case-insensitive unique email, column-level grants |
| `V2__create_accounts.sql` | 2 | `accounts`, seeded `SYS_FUNDING` / `SYS_PAYOUT`, integrity trigger (`LC008`), column-level grants |

Flyway runs on every startup as `ledgercore_owner`.

Rules (master plan A2.4, C3 "Migration plan"):
- Name files `V{n}__{description}.sql`.
- **Never edit a migration that has already been applied.** Add a new one (`V3_1__...`).
- Every migration ends with explicit `GRANT`s to `${appRole}` for the tables it creates (C6.6).
