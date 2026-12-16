-- V4: audit_logs (master plan C3, C6.5, C6.6). Runs as ledgercore_owner (Flyway).
-- Append-only record of who did what: postings, rejected and failed attempts (D9), admin actions.

CREATE TABLE audit_logs (
    id            UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    -- NULL = the system itself (bootstrap, scheduled jobs).
    actor_user_id UUID        CONSTRAINT audit_logs_actor_fk REFERENCES users (id),
    -- Exactly the Java AuditAction enum; AuditActionContractIT keeps the two in step.
    action        VARCHAR(50) NOT NULL CONSTRAINT audit_logs_action_ck CHECK (action IN (
                      'TRANSACTION_POSTED',
                      'TRANSACTION_REJECTED',
                      'TRANSACTION_FAILED',
                      'ACCOUNT_STATUS_CHANGED',
                      'BALANCE_CHECK_RUN',
                      'RECONCILIATION_UPLOADED',
                      'RISK_EVENT_REVIEWED',
                      'ADMIN_BOOTSTRAPPED')),
    entity_type   VARCHAR(40),
    entity_id     UUID,
    details       JSONB,
    ip_address    VARCHAR(45),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX audit_logs_actor_created_idx  ON audit_logs (actor_user_id, created_at DESC);
CREATE INDEX audit_logs_action_created_idx ON audit_logs (action, created_at DESC);
CREATE INDEX audit_logs_entity_idx         ON audit_logs (entity_type, entity_id);

-- Same append-only protection as the ledger (function from V3).
CREATE TRIGGER audit_logs_no_update_delete BEFORE UPDATE OR DELETE ON audit_logs
  FOR EACH ROW EXECUTE FUNCTION ledger_reject_modification();
CREATE TRIGGER audit_logs_no_truncate BEFORE TRUNCATE ON audit_logs
  FOR EACH STATEMENT EXECUTE FUNCTION ledger_reject_modification();

GRANT SELECT, INSERT ON audit_logs TO ${appRole};
