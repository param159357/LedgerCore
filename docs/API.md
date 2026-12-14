# LedgerCore — API (v1)

All endpoints are under `/api/v1`, use JSON, and exchange money only as integer **`amountPaise`** (₹1 = 100 paise). Lists are paginated with `page` and `size` (max 100).

> Status after Day 1: none of these endpoints exist yet. The temporary security config returns **403** for every path except `/actuator/health`, Swagger UI (local profile) and `/error`. Endpoints are implemented on the days shown.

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
| GET | `/accounts/{id}/transactions` | USER (owner) | paginated history with direction | 4 |
| POST | `/transfers` | USER | `Idempotency-Key`; `{sourceAccountId, destinationAccountNumber or destinationAccountId, amountPaise, description}` → 201 | 4–5 |
| POST | `/withdrawals` | USER | `Idempotency-Key`; debit own account, credit SYS_PAYOUT | 4–5 |
| GET | `/transactions/{id}` | USER (party) / ADMIN | includes journal entries | 4 |
| POST | `/admin/deposits` | ADMIN | `Idempotency-Key`; fund a customer account from SYS_FUNDING | 3–5 |
| POST | `/admin/transactions/{id}/reversal` | ADMIN | `Idempotency-Key`; `{reason}`; 409 if already reversed; 422 if a customer balance would go negative | 6 |
| PATCH | `/admin/accounts/{id}/status` | ADMIN | ACTIVE/FROZEN/CLOSED; audited; SYSTEM accounts → 422 | 2 |
| GET | `/admin/overview` | ADMIN | totals: accounts, users, volume, transactions today, open risk events, last balance check, `failedOutboxEvents` | 6–8 |
| GET | `/admin/accounts` | ADMIN | filter by status/type | 2 |
| GET | `/admin/transactions` | ADMIN | filter by type, date range, account | 4 |
| GET | `/admin/audit-logs` | ADMIN | paginated | 6 |
| POST | `/admin/balance-checks` | ADMIN | run a consistency check now | 6 |
| GET | `/admin/balance-checks` | ADMIN | report history; `/{id}` for details | 6 |
| POST | `/admin/reconciliation/batches` | ADMIN | multipart CSV + periodStart + periodEnd | 7 |
| GET | `/admin/reconciliation/batches` | ADMIN | list; `/{id}` summary; `/{id}/items?result=` | 7 |
| GET | `/admin/risk-events` | ADMIN | filter by status, rule, user | 8 |
| PATCH | `/admin/risk-events/{id}` | ADMIN | `{status: REVIEWED or DISMISSED, note}` | 8 |

Operational (not under `/api/v1`): `GET /actuator/health` (public), `/swagger-ui.html` and `/v3/api-docs` (local profile only).

## Status codes

| Code | When |
|---|---|
| 200 / 201 | success |
| 400 | validation failure (`VALIDATION_FAILED`), malformed JSON |
| 401 | not authenticated |
| 403 | wrong role |
| 404 | not found, **or not yours** (D11) |
| 409 | idempotency key reused with a different payload, duplicate email, already reversed, duplicate reconciliation file, `IDEMPOTENCY_REQUEST_IN_PROGRESS` (with `Retry-After`), `RECONCILIATION_CONFLICT` |
| 413 | upload too large |
| 422 | business rule: insufficient funds, frozen account, same account, over the limit, reversal of a reversal, `LEDGER_RULE_VIOLATION` |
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
