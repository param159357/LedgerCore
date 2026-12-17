# LedgerCore — API (v1)

All endpoints are under `/api/v1`, use JSON, and exchange money only as integer **`amountPaise`** (₹1 = 100 paise). Lists are paginated with `page` and `size` (max 100).

> Status after Day 4: the endpoints marked Day 2–4 are implemented (auth, accounts, deposits, transfers, withdrawals, transaction reads and history). Everything else under `/api/v1` needs a valid bearer token; unknown paths are denied. Other endpoints arrive on the days shown.

**Authentication:** `Authorization: Bearer <accessToken>` from `POST /auth/login`. HS256 JWT with claims `iss=ledgercore`, `sub` (user UUID), `role`, `iat`, `exp` (15 min default). The user identity is always taken from the token, never from the request body or query.

## Endpoints

| Method | Path | Role | Notes | Day |
|---|---|---|---|---|
| POST | `/auth/register` | public | email, password (min 10 chars), fullName → 201 | 2 |
| POST | `/auth/login` | public | → `{accessToken, tokenType, expiresIn}`; generic error on failure | 2 |
| GET | `/auth/me` | USER/ADMIN | current user | 2 |
| POST | `/accounts` | USER | create an INR account for the current user | 2 |
| GET | `/accounts` | USER | my accounts | 2 |
| GET | `/accounts/{id}` | USER (owner) | 404 if not the owner | 2 |
| GET | `/accounts/{id}/balance` | USER (owner) | from the projection | 2 |
| GET | `/accounts/{id}/transactions` | USER (owner) | paginated history, newest first, with this account's direction and the counterparty | 4 |
| POST | `/transfers` | USER | `Idempotency-Key`; `{sourceAccountId, destinationAccountNumber or destinationAccountId, amountPaise, description}` → 201 | 4 (replay: 5) |
| POST | `/withdrawals` | USER | `Idempotency-Key`; `{accountId, amountPaise, description}`; debit own account, credit SYS_PAYOUT → 201 | 4 (replay: 5) |
| GET | `/transactions/{id}` | USER (party) / ADMIN | includes journal entries; 404 if not a party | 3 |
| POST | `/admin/deposits` | ADMIN | `Idempotency-Key`; `{accountId, amountPaise, description}`; fund a customer account from SYS_FUNDING → 201 | 3 (replay: 5) |
| POST | `/admin/transactions/{id}/reversal` | ADMIN | `Idempotency-Key`; `{reason}`; 409 if already reversed; 422 if a customer balance would go negative | 6 |
| PATCH | `/admin/accounts/{id}/status` | ADMIN | ACTIVE/FROZEN/CLOSED; SYSTEM accounts → 422 `SYSTEM_ACCOUNT_IMMUTABLE`; CLOSED is final (`ACCOUNT_CLOSED`) and needs balance 0 (`ACCOUNT_BALANCE_NOT_ZERO`); writes an `ACCOUNT_STATUS_CHANGED` audit row (Day 3) | 2 |
| GET | `/admin/overview` | ADMIN | totals: accounts, users, volume, transactions today, open risk events, last balance check, `failedOutboxEvents` | 6–8 |
| GET | `/admin/accounts` | ADMIN | filter by status/type | 2 |
| GET | `/admin/transactions` | ADMIN | filter by `type`, `accountId`, `from` (inclusive), `to` (exclusive, ISO-8601 instants); newest first | 4 |
| GET | `/admin/audit-logs` | ADMIN | paginated | 6 |
| POST | `/admin/balance-checks` | ADMIN | run a consistency check now | 6 |
| GET | `/admin/balance-checks` | ADMIN | report history; `/{id}` for details | 6 |
| POST | `/admin/reconciliation/batches` | ADMIN | multipart CSV + periodStart + periodEnd | 7 |
| GET | `/admin/reconciliation/batches` | ADMIN | list; `/{id}` summary; `/{id}/items?result=` | 7 |
| GET | `/admin/risk-events` | ADMIN | filter by status, rule, user | 8 |
| PATCH | `/admin/risk-events/{id}` | ADMIN | `{status: REVIEWED or DISMISSED, note}` | 8 |

Operational (not under `/api/v1`): `GET /actuator/health` (public), `/actuator/metrics` and `/actuator/prometheus` (ADMIN token, until Day 10), `/swagger-ui.html` and `/v3/api-docs` (local profile only; use **Authorize** to paste a token).

## Status codes

| Code | When |
|---|---|
| 200 / 201 | success |
| 400 | validation failure (`VALIDATION_FAILED`), malformed JSON |
| 401 | not authenticated |
| 403 | wrong role |
| 404 | not found, **or not yours** (D11) |
| 409 | `DUPLICATE_POSTING` (same `Idempotency-Key` posted twice, Day 3–4), idempotency key reused with a different payload, duplicate email, already reversed, duplicate reconciliation file, `IDEMPOTENCY_REQUEST_IN_PROGRESS` (with `Retry-After`), `RECONCILIATION_CONFLICT` |
| 413 | upload too large |
| 422 | business rule: `INSUFFICIENT_FUNDS`, `ACCOUNT_NOT_ACTIVE`, same account, `AMOUNT_OVER_LIMIT`, `NOT_A_CUSTOMER_ACCOUNT`, reversal of a reversal, `LEDGER_RULE_VIOLATION` |
| 429 | rate limited |
| 500 | generic `INTERNAL_ERROR`, never leaking internals |
| 503 | `LOCK_TIMEOUT` (safe to retry with the same key) |

## Error format (implemented on Day 1)

Every error is an RFC 7807 `ProblemDetail` (`Content-Type: application/problem+json`) with a stable `code` and a `traceId` that matches the server log.

**422 business rule**
```json
{
  "type": "about:blank",
  "title": "Unprocessable Content",
  "status": 422,
  "detail": "Balance is too low.",
  "instance": "/api/v1/withdrawals",
  "code": "INSUFFICIENT_FUNDS",
  "traceId": "6f1c2a7e-2f8c-4a3b-9a51-0f6c9b7d2e11"
}
```

**400 validation**
```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed.",
  "code": "VALIDATION_FAILED",
  "errors": [
    { "field": "amountPaise", "message": "must be greater than 0" },
    { "field": "sourceAccountId", "message": "must not be null" }
  ],
  "traceId": "…"
}
```

**500 unexpected** (the cause is logged with the same `traceId`, never returned)
```json
{ "title": "Internal Server Error", "status": 500, "detail": "An unexpected error occurred.", "code": "INTERNAL_ERROR", "traceId": "…" }
```

Framework errors (malformed JSON, unsupported media type, unknown path) use the same shape, with `code` set to the HTTP status name (e.g. `BAD_REQUEST`).

## Day 2 examples (implemented)

```http
POST /api/v1/auth/register
{"email": "asha@example.com", "password": "correct-horse-battery", "fullName": "Asha Rao"}
→ 201 {"id": "5374c92f-…", "email": "asha@example.com", "fullName": "Asha Rao", "role": "USER", "createdAt": "…"}
→ 409 {"code": "EMAIL_ALREADY_REGISTERED", …}   (same email in any letter case)
→ 400 {"code": "VALIDATION_FAILED", "errors": [{"field": "password", "message": "size must be between 10 and 72"}], …}

POST /api/v1/auth/login
{"email": "asha@example.com", "password": "correct-horse-battery"}
→ 200 {"accessToken": "eyJ…", "tokenType": "Bearer", "expiresIn": 900}
→ 401 {"code": "INVALID_CREDENTIALS", "detail": "Invalid email or password.", …}  (unknown email, wrong password and disabled user all look the same)

POST /api/v1/accounts                       (USER token, no body)
→ 201 {"id": "d8bc725c-…", "accountNumber": "LC4009305698", "currency": "INR", "status": "ACTIVE", "balancePaise": 0, "createdAt": "…"}

GET /api/v1/accounts?page=0&size=20         → 200 {"content": […], "page": 0, "size": 20, "totalElements": 1, "totalPages": 1}
GET /api/v1/accounts/{id}/balance           → 200 {"accountId": "…", "accountNumber": "LC…", "currency": "INR", "balancePaise": 0, "balanceFormatted": "₹0.00"}
GET /api/v1/accounts/{someone-else's id}    → 404 {"code": "RESOURCE_NOT_FOUND", "detail": "Account not found."}

GET /api/v1/admin/accounts?status=FROZEN&type=CUSTOMER   (ADMIN token) → 200 page of accounts incl. ownerUserId, type, systemCode
PATCH /api/v1/admin/accounts/{id}/status {"status": "FROZEN"} → 200 account with new status and version
```

Security errors (from the filter chain) use the same ProblemDetail shape: 401 `UNAUTHORIZED` (with `WWW-Authenticate: Bearer`; the reason a token was rejected is never revealed) and 403 `FORBIDDEN`. Concurrent edits of the same row → 409 `CONCURRENT_MODIFICATION`.

## Day 3 examples (implemented)

```http
POST /api/v1/admin/deposits                 (ADMIN token)
Idempotency-Key: fund-asha-001              (required; 1–100 of [A-Za-z0-9_-])
{"accountId": "d8bc725c-…", "amountPaise": 250000, "description": "Opening balance"}
→ 201  Location: /api/v1/transactions/7c1e…
   {"id": "7c1e…", "reference": "TXN-20261216-7KQ2M9XHAD", "type": "DEPOSIT", "status": "POSTED",
    "amountPaise": 250000, "currency": "INR", "sourceAccountId": "<SYS_FUNDING id>", "destinationAccountId": "d8bc725c-…",
    "reversesTransactionId": null, "description": "Opening balance", "createdAt": "…",
    "entries": [{"id": "…", "accountId": "<SYS_FUNDING id>", "direction": "DEBIT",  "amountPaise": 250000, "createdAt": "…"},
                {"id": "…", "accountId": "d8bc725c-…",       "direction": "CREDIT", "amountPaise": 250000, "createdAt": "…"}]}
→ 409 {"code": "DUPLICATE_POSTING"}          same key again (Day 5 turns this into a replay of the 201)
→ 422 {"code": "ACCOUNT_NOT_ACTIVE"}         frozen/closed account (rejection is audited and committed)
→ 422 {"code": "AMOUNT_OVER_LIMIT"}          over LEDGERCORE_MAX_TRANSACTION_PAISE (default 100000000)
→ 422 {"code": "NOT_A_CUSTOMER_ACCOUNT"}     SYS_FUNDING / SYS_PAYOUT as the target
→ 404 {"code": "RESOURCE_NOT_FOUND"}         unknown account
→ 400 {"code": "VALIDATION_FAILED", "errors": [{"field": "Idempotency-Key", "message": "must match …"}]}
→ 403                                        USER token

GET /api/v1/transactions/{id}               (party USER or ADMIN) → 200 same shape; anyone else → 404
```

Every posted deposit writes a `TRANSACTION_POSTED` audit row in the same transaction; rejections write `TRANSACTION_REJECTED`; unexpected failures write `TRANSACTION_FAILED` after the rollback.

## Day 4 examples (implemented)

```http
POST /api/v1/transfers                      (USER token)
Idempotency-Key: rent-2026-12
{"sourceAccountId": "d8bc725c-…", "destinationAccountNumber": "LC5295309860", "amountPaise": 1500000, "description": "Rent"}
→ 201 same shape as a deposit (type TRANSFER, two entries)
→ 422 INSUFFICIENT_FUNDS | ACCOUNT_NOT_ACTIVE      found after locking; rejection audited and committed
→ 422 SAME_ACCOUNT | NOT_A_CUSTOMER_ACCOUNT | AMOUNT_OVER_LIMIT   found before posting; audited afterwards
→ 404 "Account not found."                  source isn't mine (not audited)
→ 404 "Destination account not found."
→ 400 VALIDATION_FAILED                     both or neither destination fields, amount ≤ 0, bad/missing key
→ 403                                       ADMIN token

POST /api/v1/withdrawals {"accountId": "d8bc725c-…", "amountPaise": 50000}   → 201 (type WITHDRAWAL, destination SYS_PAYOUT)

GET /api/v1/accounts/{id}/transactions?page=0&size=20
→ 200 {"content": [{"transactionId": "…", "reference": "TXN-…", "type": "TRANSFER", "direction": "DEBIT",
                    "amountPaise": 1500000, "counterpartyAccountId": "…", "description": "Rent", "createdAt": "…"}, …],
       "page": 0, "size": 20, "totalElements": 3, "totalPages": 1}

GET /api/v1/admin/transactions?type=TRANSFER&accountId=…&from=2026-12-01T00:00:00Z&to=2027-01-01T00:00:00Z
→ 200 page of {id, reference, type, amountPaise, currency, sourceAccountId, destinationAccountId, initiatedByUserId, …}
```

## Request/response examples (target)

**Register** — `POST /api/v1/auth/register`
```json
{ "email": "asha@example.com", "password": "correct-horse-battery", "fullName": "Asha Rao" }
```
→ `201 { "id": "…", "email": "asha@example.com", "fullName": "Asha Rao", "role": "USER" }`

**Login** — `POST /api/v1/auth/login` → `200 { "accessToken": "eyJ…", "tokenType": "Bearer", "expiresIn": 900 }`

**Transfer** — `POST /api/v1/transfers`, headers `Authorization: Bearer …`, `Idempotency-Key: 7d4f-transfer-001`
```json
{ "sourceAccountId": "9b2e…", "destinationAccountNumber": "LC0000001234", "amountPaise": 250000, "description": "Rent share" }
```
→ `201`
```json
{ "transactionId": "…", "reference": "TXN-20261214-AB12CD", "type": "TRANSFER", "amountPaise": 250000, "status": "POSTED" }
```
Same key + same body again → the same `201` body with header `Idempotent-Replayed: true`. Same key + different body → `409 IDEMPOTENCY_KEY_REUSED`.

**Insufficient funds** → `422 INSUFFICIENT_FUNDS` (stored, so a retry with the same key replays the 422).

## Idempotency-Key rules

Required on POST transfers, withdrawals, deposits and reversals; 1–100 characters from `[A-Za-z0-9_-]`; scoped per user. Records are permanent (D17). Details in `CONCURRENCY.md`.
