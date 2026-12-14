# Flyway migrations

Day 1 deliberately has **no migrations**: the first real schema (`V1__create_users.sql`) arrives on Day 2.
Flyway is still configured and runs on every startup as `ledgercore_owner`.

Rules (master plan A2.4, C3 "Migration plan"):
- Name files `V{n}__{description}.sql`.
- **Never edit a migration that has already been applied.** Add a new one (`V3_1__...`).
- Every migration ends with explicit `GRANT`s to `${appRole}` for the tables it creates (C6.6).
