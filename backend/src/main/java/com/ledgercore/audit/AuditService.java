package com.ledgercore.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

/**
 * Writes {@code audit_logs} rows (append-only; the app role has SELECT and INSERT only).
 * <ul>
 *   <li>{@link #record} JOINS the caller's transaction ({@code MANDATORY}): the audit row commits or
 *       rolls back together with the action it describes.</li>
 *   <li>{@link #recordRejection} and {@link #recordFailure} are for requests whose main transaction
 *       was ROLLED BACK, so they need their own transaction. They use an explicit
 *       {@link TransactionTemplate} with {@code REQUIRES_NEW}, not an annotated method: a
 *       {@code @Transactional} self-call would bypass the Spring proxy and silently join the outer
 *       transaction (C9). They must be called after the main transaction has ended, so one request
 *       never holds two pooled connections at once; that is checked, not just documented.</li>
 * </ul>
 */
@Service
public class AuditService {

    private static final String INSERT = """
            INSERT INTO audit_logs (id, actor_user_id, action, entity_type, entity_id, details)
            VALUES (:id, :actor, :action, :entityType, :entityId, CAST(:details AS jsonb))
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final TransactionTemplate newTransaction;

    public AuditService(JdbcClient jdbc, JsonMapper json, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.json = json;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Writes an audit row inside the caller's transaction and returns its id. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID record(UUID actorUserId, AuditAction action, String entityType, UUID entityId,
                       Map<String, ?> details) {
        return insert(actorUserId, action, entityType, entityId, details);
    }

    /**
     * {@code TRANSACTION_REJECTED} for a business-rule failure found BEFORE the posting (thrown 422,
     * main transaction rolled back). Rejections found after locking are recorded by the service
     * itself, inside the posting transaction, with {@link #record}.
     */
    public UUID recordRejection(UUID actorUserId, String operation, String code, String entityType, UUID entityId) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("operation", operation);
        details.put("code", code);
        return inNewTransaction(actorUserId, AuditAction.TRANSACTION_REJECTED, entityType, entityId, details);
    }

    /**
     * {@code TRANSACTION_FAILED} for an unexpected error. Only the exception class is stored: no
     * message, no stack trace (they can contain SQL, values or internals).
     */
    public UUID recordFailure(UUID actorUserId, String operation, Throwable error, String entityType, UUID entityId) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("operation", operation);
        details.put("exception", error.getClass().getName());
        return inNewTransaction(actorUserId, AuditAction.TRANSACTION_FAILED, entityType, entityId, details);
    }

    private UUID inNewTransaction(UUID actorUserId, AuditAction action, String entityType, UUID entityId,
                                  Map<String, ?> details) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(
                    "recordRejection/recordFailure must be called after the main transaction has ended");
        }
        return newTransaction.execute(status -> insert(actorUserId, action, entityType, entityId, details));
    }

    private UUID insert(UUID actorUserId, AuditAction action, String entityType, UUID entityId, Map<String, ?> details) {
        UUID id = UUID.randomUUID();
        jdbc.sql(INSERT)
                .param("id", id)
                .param("actor", actorUserId)
                .param("action", action.name())
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("details", details == null ? null : json.writeValueAsString(details))
                .update();
        return id;
    }
}
