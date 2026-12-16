-- V3: the double-entry ledger (master plan C3, C4, C6.1–C6.5, C6.6).
-- Runs as ledgercore_owner (Flyway). Every function below is owned by the owner.
--
-- The rule this file enforces, in the database itself:
--   every transaction has EXACTLY two legs: one DEBIT of amount_paise on source_account_id and one
--   CREDIT of amount_paise on destination_account_id. Each type then restricts which accounts may be
--   the source and the destination (C6.1). The balance projection changes only through those legs.

-- ---------------------------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------------------------

CREATE TABLE transactions (
    id                      UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    reference               VARCHAR(40)  NOT NULL CONSTRAINT transactions_reference_uq UNIQUE,
    type                    VARCHAR(12)  NOT NULL
                            CONSTRAINT transactions_type_ck
                            CHECK (type IN ('DEPOSIT', 'TRANSFER', 'WITHDRAWAL', 'REVERSAL')),
    -- Only posted transactions are stored; rejected attempts live in audit_logs (D9).
    status                  VARCHAR(10)  NOT NULL DEFAULT 'POSTED'
                            CONSTRAINT transactions_status_ck CHECK (status = 'POSTED'),
    amount_paise            BIGINT       NOT NULL CONSTRAINT transactions_amount_positive_ck CHECK (amount_paise > 0),
    currency                CHAR(3)      NOT NULL CONSTRAINT transactions_currency_ck CHECK (currency = 'INR'),
    source_account_id       UUID         NOT NULL CONSTRAINT transactions_source_fk REFERENCES accounts (id),
    destination_account_id  UUID         NOT NULL CONSTRAINT transactions_destination_fk REFERENCES accounts (id),
    initiated_by_user_id    UUID         NOT NULL CONSTRAINT transactions_initiator_fk REFERENCES users (id),
    -- D6: a reversal points at its original; UNIQUE means an original is reversed at most once.
    reverses_transaction_id UUID         CONSTRAINT transactions_reverses_fk REFERENCES transactions (id)
                                         CONSTRAINT transactions_reverses_transaction_id_key UNIQUE,
    description             VARCHAR(255),
    -- D17: a permanent duplicate guard on the financial table itself (idempotency table comes on Day 5).
    idempotency_key         VARCHAR(100) NOT NULL,
    -- Forced to txid_current() by the BEFORE INSERT trigger; legs must be added in this DB transaction.
    posting_txid            BIGINT       NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT transactions_distinct_accounts_ck CHECK (source_account_id <> destination_account_id),
    CONSTRAINT transactions_reversal_link_ck CHECK ((type = 'REVERSAL') = (reverses_transaction_id IS NOT NULL)),
    CONSTRAINT transactions_idempotency_key_uq UNIQUE (initiated_by_user_id, idempotency_key)
);

CREATE INDEX transactions_source_created_idx      ON transactions (source_account_id, created_at DESC);
CREATE INDEX transactions_destination_created_idx ON transactions (destination_account_id, created_at DESC);
CREATE INDEX transactions_created_idx             ON transactions (created_at);
CREATE INDEX transactions_initiator_created_idx   ON transactions (initiated_by_user_id, created_at DESC);

CREATE TABLE journal_entries (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID        NOT NULL CONSTRAINT journal_entries_transaction_fk REFERENCES transactions (id),
    account_id     UUID        NOT NULL CONSTRAINT journal_entries_account_fk REFERENCES accounts (id),
    direction      VARCHAR(6)  NOT NULL CONSTRAINT journal_entries_direction_ck CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount_paise   BIGINT      NOT NULL CONSTRAINT journal_entries_amount_positive_ck CHECK (amount_paise > 0),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- At most one DEBIT and one CREDIT per transaction: a third leg fails with 23505.
    -- Its index also serves "legs of transaction X" lookups, so no separate (transaction_id) index.
    CONSTRAINT journal_entries_one_leg_per_direction UNIQUE (transaction_id, direction)
);

-- Account history and the Day 6 balance check (SUM of an account's legs).
CREATE INDEX journal_entries_account_created_idx ON journal_entries (account_id, created_at);

-- ---------------------------------------------------------------------------------------------
-- C6.1 Transaction semantics (BEFORE INSERT on transactions)
-- ---------------------------------------------------------------------------------------------
CREATE FUNCTION ledger_validate_transaction() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  src  accounts%ROWTYPE;
  dst  accounts%ROWTYPE;
  orig transactions%ROWTYPE;
  initiator_role TEXT;
BEGIN
  -- Forced, whatever the INSERT said: binds the legs to THIS database transaction (C6.2).
  NEW.posting_txid := txid_current();

  -- Lock both accounts in id order. On the application path this is a no-op, because
  -- LedgerPostingService already holds FOR UPDATE. On any other path it keeps the status read
  -- below true until COMMIT: a concurrent freeze must wait for this transaction.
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
  -- Every posting type, REVERSAL included, needs both accounts ACTIVE (same rule as the app).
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

-- ---------------------------------------------------------------------------------------------
-- C6.2 Leg validation (BEFORE INSERT on journal_entries)
-- ---------------------------------------------------------------------------------------------
CREATE FUNCTION ledger_validate_entry() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE t transactions%ROWTYPE;
BEGIN
  SELECT * INTO t FROM transactions WHERE id = NEW.transaction_id;
  -- A leg can only be added by the DB transaction that created its parent: no late appends.
  IF t.id IS NULL OR t.posting_txid <> txid_current() THEN
    RAISE EXCEPTION 'Legs can only be added in the DB transaction that created %', NEW.transaction_id
      USING ERRCODE = 'LC002';
  END IF;
  -- Legs are not free-form: DEBIT = source, CREDIT = destination, both exactly the amount.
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

-- ---------------------------------------------------------------------------------------------
-- C6.3 Balance projection maintained by the database
-- ---------------------------------------------------------------------------------------------
-- SECURITY DEFINER: runs with the OWNER's rights, so it can update balance_paise, which the app
-- role has no UPDATE privilege on. search_path is pinned so a caller can't redirect "accounts".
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

-- Same statement as the leg insert: if this fails (CHECK 23514, overflow), the leg fails too.
CREATE TRIGGER journal_entries_apply_balance
AFTER INSERT ON journal_entries
FOR EACH ROW EXECUTE FUNCTION ledger_apply_entry_to_balance();

CREATE FUNCTION ledger_guard_balance_column() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' AND NEW.balance_paise <> 0 THEN
    RAISE EXCEPTION 'Accounts must be created with balance 0' USING ERRCODE = 'LC006';
  END IF;
  -- pg_trigger_depth() = 1: fired by a top-level statement → reject.
  -- >= 2: the UPDATE came from inside SOME trigger function. PostgreSQL doesn't say which one; in
  -- this schema the only such function is ledger_apply_entry_to_balance. Against the app role the
  -- real control is privileges (no UPDATE on the column, no TRIGGER/CREATE); this is defence in depth.
  IF TG_OP = 'UPDATE' AND NEW.balance_paise IS DISTINCT FROM OLD.balance_paise
     AND pg_trigger_depth() < 2 THEN
    RAISE EXCEPTION 'balance_paise can only change through journal postings' USING ERRCODE = 'LC006';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER accounts_guard_balance
BEFORE INSERT OR UPDATE ON accounts
FOR EACH ROW EXECUTE FUNCTION ledger_guard_balance_column();

-- ---------------------------------------------------------------------------------------------
-- C6.4 Completeness at COMMIT (deferred constraint triggers)
-- ---------------------------------------------------------------------------------------------
-- Rows arrive one at a time, so after the first leg a posting is temporarily incomplete. That is
-- fine inside the DB transaction; the check runs at COMMIT, when all legs are present.
CREATE FUNCTION ledger_assert_balanced() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_txn UUID;
  v_amount BIGINT; v_debits NUMERIC; v_credits NUMERIC; v_legs INT;
BEGIN
  -- IF, not CASE: PL/pgSQL would evaluate NEW.transaction_id on a transactions row → 42703.
  IF TG_TABLE_NAME = 'transactions' THEN v_txn := NEW.id; ELSE v_txn := NEW.transaction_id; END IF;
  SELECT amount_paise INTO v_amount FROM transactions WHERE id = v_txn;
  SELECT COALESCE(SUM(amount_paise) FILTER (WHERE direction = 'DEBIT'), 0),
         COALESCE(SUM(amount_paise) FILTER (WHERE direction = 'CREDIT'), 0),
         COUNT(*)
    INTO v_debits, v_credits, v_legs
    FROM journal_entries WHERE transaction_id = v_txn;
  IF v_legs <> 2 OR v_debits <> v_amount OR v_credits <> v_amount THEN   -- exactly 2, both = amount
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

-- ---------------------------------------------------------------------------------------------
-- C6.5 Append-only protection
-- ---------------------------------------------------------------------------------------------
-- Mistakes are corrected with a REVERSAL (Day 6), never by editing history.
CREATE FUNCTION ledger_reject_modification() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION '% on % is not allowed: table is append-only', TG_OP, TG_TABLE_NAME
    USING ERRCODE = 'LC003';
END $$;

CREATE TRIGGER transactions_no_update_delete BEFORE UPDATE OR DELETE ON transactions
  FOR EACH ROW EXECUTE FUNCTION ledger_reject_modification();
CREATE TRIGGER transactions_no_truncate BEFORE TRUNCATE ON transactions
  FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_modification();

CREATE TRIGGER journal_entries_no_update_delete BEFORE UPDATE OR DELETE ON journal_entries
  FOR EACH ROW EXECUTE FUNCTION ledger_reject_modification();
CREATE TRIGGER journal_entries_no_truncate BEFORE TRUNCATE ON journal_entries
  FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_modification();

-- ---------------------------------------------------------------------------------------------
-- Grants (C6.6): append-only for the app role. No UPDATE, DELETE, TRUNCATE or TRIGGER.
-- ---------------------------------------------------------------------------------------------
GRANT SELECT, INSERT ON transactions, journal_entries TO ${appRole};
