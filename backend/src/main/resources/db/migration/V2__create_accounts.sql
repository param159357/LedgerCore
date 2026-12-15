-- V2: accounts + seeded system accounts + account integrity guard (master plan C3, C6.3a, C6.6).
-- Runs as ledgercore_owner (Flyway).

CREATE TABLE accounts (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    account_number VARCHAR(20) NOT NULL CONSTRAINT accounts_account_number_uq UNIQUE,
    owner_user_id  UUID        CONSTRAINT accounts_owner_fk REFERENCES users (id),
    type           VARCHAR(10) NOT NULL DEFAULT 'CUSTOMER'
                   CONSTRAINT accounts_type_ck CHECK (type IN ('CUSTOMER', 'SYSTEM')),
    system_code    VARCHAR(30) CONSTRAINT accounts_system_code_uq UNIQUE,
    currency       CHAR(3)     NOT NULL CONSTRAINT accounts_currency_ck CHECK (currency = 'INR'),
    status         VARCHAR(10) NOT NULL DEFAULT 'ACTIVE'
                   CONSTRAINT accounts_status_ck CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    -- Balance projection in paise. From Day 3 it is maintained ONLY by the journal trigger (C6.3).
    balance_paise  BIGINT      NOT NULL DEFAULT 0,
    allow_negative BOOLEAN     NOT NULL DEFAULT false,
    version        BIGINT      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- Customer balances can never go below zero; only system accounts may (D3).
    CONSTRAINT accounts_non_negative_ck CHECK (allow_negative OR balance_paise >= 0),
    -- A customer account has an owner and no system code; a system account the reverse.
    CONSTRAINT accounts_type_shape_ck CHECK (
        (type = 'CUSTOMER' AND owner_user_id IS NOT NULL AND system_code IS NULL)
        OR (type = 'SYSTEM' AND owner_user_id IS NULL AND system_code IS NOT NULL)),
    -- Only system accounts may be allowed to go negative.
    CONSTRAINT accounts_negative_only_system_ck CHECK (type = 'SYSTEM' OR allow_negative = false)
);

-- "My accounts" lookups.
CREATE INDEX accounts_owner_idx ON accounts (owner_user_id);

-- Account integrity (C6.3a). Column grants below already stop the app role from choosing
-- type/system_code/allow_negative/status/balance; this trigger checks what grants can't:
--   * only the table owner (migrations) may create SYSTEM accounts or change their status;
--   * a customer account's owner must be an existing, enabled USER (not an ADMIN).
-- The owner check compares current_user with the table's owner, so no role name is hard-coded.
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

-- System accounts (D2). Inserted here as the table owner, so the trigger allows them.
-- SYS_FUNDING: money entering the platform (admin deposits). SYS_PAYOUT: money leaving (withdrawals).
INSERT INTO accounts (account_number, type, system_code, currency, allow_negative)
VALUES ('SYS-FUNDING', 'SYSTEM', 'SYS_FUNDING', 'INR', true),
       ('SYS-PAYOUT',  'SYSTEM', 'SYS_PAYOUT',  'INR', true);

-- Grants (C6.6). The app role can INSERT only these columns, so every account it creates is an
-- ACTIVE CUSTOMER account with balance 0, allow_negative = false and no system_code.
-- UPDATE only on (status, updated_at, version): also what SELECT ... FOR UPDATE needs. No DELETE.
GRANT SELECT ON accounts TO ${appRole};
GRANT INSERT (id, account_number, owner_user_id, currency, version, created_at, updated_at)
  ON accounts TO ${appRole};
GRANT UPDATE (status, updated_at, version) ON accounts TO ${appRole};
