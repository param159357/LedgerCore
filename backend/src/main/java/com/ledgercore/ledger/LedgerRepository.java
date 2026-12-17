package com.ledgercore.ledger;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.ledgercore.account.AccountStatus;
import com.ledgercore.account.AccountType;

/**
 * Native SQL for the ledger (C4). {@link JdbcClient}, not JPA, because every statement and every lock
 * here must be explicit and reviewable: no flush ordering, dirty checking or lazy loading.
 * <p>
 * The insert methods are package-private: only {@link LedgerPostingService} (same package) can write
 * {@code transactions} and {@code journal_entries}. There is no "update balance" method: the
 * database maintains {@code accounts.balance_paise} from the legs (C6.3).
 */
@Repository
public class LedgerRepository {

    private static final String TRANSACTION_COLUMNS = """
            id, reference, type, status, amount_paise, currency, source_account_id, destination_account_id,
            initiated_by_user_id, reverses_transaction_id, description, created_at""";

    private final JdbcClient jdbc;

    public LedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Locks the accounts in ONE statement, ordered by id (C5): two postings touching the same two
     * accounts always lock them in the same order, so they can't deadlock each other.
     */
    List<LockedAccount> lockAccounts(Collection<UUID> accountIds) {
        return jdbc.sql("""
                        SELECT id, type, system_code, owner_user_id, currency, status, balance_paise, allow_negative
                        FROM accounts
                        WHERE id IN (:ids)
                        ORDER BY id
                        FOR UPDATE
                        """)
                .param("ids", accountIds)
                .query((rs, n) -> new LockedAccount(
                        rs.getObject("id", UUID.class),
                        AccountType.valueOf(rs.getString("type")),
                        rs.getString("system_code"),
                        rs.getObject("owner_user_id", UUID.class),
                        rs.getString("currency"),
                        AccountStatus.valueOf(rs.getString("status")),
                        rs.getLong("balance_paise"),
                        rs.getBoolean("allow_negative")))
                .list();
    }

    /** {@code posting_txid} is not sent: the BEFORE INSERT trigger forces it to {@code txid_current()}. */
    void insertTransaction(UUID id, String reference, String currency, PostingRequest req) {
        jdbc.sql("""
                        INSERT INTO transactions (id, reference, type, amount_paise, currency, source_account_id,
                            destination_account_id, initiated_by_user_id, reverses_transaction_id, description,
                            idempotency_key)
                        VALUES (:id, :reference, :type, :amount, :currency, :source, :destination, :initiatedBy,
                            :reverses, :description, :idempotencyKey)
                        """)
                .param("id", id)
                .param("reference", reference)
                .param("type", req.type().name())
                .param("amount", req.amountPaise())
                .param("currency", currency)
                .param("source", req.sourceAccountId())
                .param("destination", req.destinationAccountId())
                .param("initiatedBy", req.initiatedBy())
                .param("reverses", req.reversesTransactionId())
                .param("description", req.description())
                .param("idempotencyKey", req.idempotencyKey())
                .update();
    }

    void insertEntry(UUID transactionId, EntryDirection direction, UUID accountId, long amountPaise) {
        jdbc.sql("""
                        INSERT INTO journal_entries (id, transaction_id, account_id, direction, amount_paise)
                        VALUES (:id, :transactionId, :accountId, :direction, :amount)
                        """)
                .param("id", UUID.randomUUID())
                .param("transactionId", transactionId)
                .param("accountId", accountId)
                .param("direction", direction.name())
                .param("amount", amountPaise)
                .update();
    }

    // ---- reads ----------------------------------------------------------------------------------

    public Optional<UUID> findSystemAccountId(String systemCode) {
        return jdbc.sql("SELECT id FROM accounts WHERE system_code = :code")
                .param("code", systemCode)
                .query(UUID.class)
                .optional();
    }

    public Optional<TransactionView> findTransaction(UUID id) {
        return jdbc.sql("SELECT " + TRANSACTION_COLUMNS + " FROM transactions WHERE id = :id")
                .param("id", id)
                .query(LedgerRepository::mapTransaction)
                .optional();
    }

    /** The legs of a transaction: DEBIT first, then CREDIT. */
    public List<JournalEntryView> findEntries(UUID transactionId) {
        return jdbc.sql("""
                        SELECT id, transaction_id, account_id, direction, amount_paise, created_at
                        FROM journal_entries
                        WHERE transaction_id = :id
                        ORDER BY CASE direction WHEN 'DEBIT' THEN 0 ELSE 1 END
                        """)
                .param("id", transactionId)
                .query((rs, n) -> new JournalEntryView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("transaction_id", UUID.class),
                        rs.getObject("account_id", UUID.class),
                        EntryDirection.valueOf(rs.getString("direction")),
                        rs.getLong("amount_paise"),
                        instant(rs, "created_at")))
                .list();
    }

    /** {@code true} if the user owns the source or the destination account of the transaction. */
    public boolean isParty(UUID transactionId, UUID userId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                          SELECT 1 FROM transactions t
                          JOIN accounts a ON a.id IN (t.source_account_id, t.destination_account_id)
                          WHERE t.id = :txn AND a.owner_user_id = :user)
                        """)
                .param("txn", transactionId)
                .param("user", userId)
                .query(Boolean.class)
                .single();
    }

    /**
     * One account's history, newest first: one row per journal leg on that account, so the direction
     * is the account's own side (DEBIT = money out, CREDIT = money in). Uses the
     * {@code (account_id, created_at)} index.
     */
    public List<AccountHistoryEntry> findAccountHistory(UUID accountId, int limit, long offset) {
        return jdbc.sql("""
                        SELECT t.id, t.reference, t.type, e.direction, e.amount_paise,
                               CASE e.direction WHEN 'DEBIT' THEN t.destination_account_id
                                                ELSE t.source_account_id END AS counterparty,
                               t.description, e.created_at
                        FROM journal_entries e
                        JOIN transactions t ON t.id = e.transaction_id
                        WHERE e.account_id = :account
                        ORDER BY e.created_at DESC, e.id
                        LIMIT :limit OFFSET :offset
                        """)
                .param("account", accountId)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, n) -> new AccountHistoryEntry(
                        rs.getObject("id", UUID.class),
                        rs.getString("reference"),
                        TransactionType.valueOf(rs.getString("type")),
                        EntryDirection.valueOf(rs.getString("direction")),
                        rs.getLong("amount_paise"),
                        rs.getObject("counterparty", UUID.class),
                        rs.getString("description"),
                        instant(rs, "created_at")))
                .list();
    }

    public long countAccountHistory(UUID accountId) {
        return jdbc.sql("SELECT count(*) FROM journal_entries WHERE account_id = :account")
                .param("account", accountId)
                .query(Long.class)
                .single();
    }

    /** Admin search; every filter is optional ({@code null} = any). {@code to} is exclusive. */
    public List<TransactionView> searchTransactions(TransactionType type, UUID accountId, Instant from, Instant to,
                                                    int limit, long offset) {
        return jdbc.sql("SELECT " + TRANSACTION_COLUMNS + " FROM transactions WHERE " + SEARCH_FILTER
                        + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset")
                .params(searchParams(type, accountId, from, to))
                .param("limit", limit)
                .param("offset", offset)
                .query(LedgerRepository::mapTransaction)
                .list();
    }

    public long countTransactions(TransactionType type, UUID accountId, Instant from, Instant to) {
        return jdbc.sql("SELECT count(*) FROM transactions WHERE " + SEARCH_FILTER)
                .params(searchParams(type, accountId, from, to))
                .query(Long.class)
                .single();
    }

    // CASTs give PostgreSQL a type for parameters that may be NULL.
    private static final String SEARCH_FILTER = """
            (CAST(:type AS varchar) IS NULL OR type = CAST(:type AS varchar))
              AND (CAST(:account AS uuid) IS NULL
                   OR source_account_id = CAST(:account AS uuid) OR destination_account_id = CAST(:account AS uuid))
              AND (CAST(:from AS timestamptz) IS NULL OR created_at >= CAST(:from AS timestamptz))
              AND (CAST(:to AS timestamptz) IS NULL OR created_at < CAST(:to AS timestamptz))
            """;

    private static java.util.Map<String, Object> searchParams(TransactionType type, UUID accountId, Instant from,
                                                              Instant to) {
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        params.put("type", type == null ? null : type.name());
        params.put("account", accountId);
        params.put("from", from == null ? null : from.atOffset(ZoneOffset.UTC));
        params.put("to", to == null ? null : to.atOffset(ZoneOffset.UTC));
        return params;
    }

    private static TransactionView mapTransaction(ResultSet rs, int rowNum) throws SQLException {
        return new TransactionView(
                rs.getObject("id", UUID.class),
                rs.getString("reference"),
                TransactionType.valueOf(rs.getString("type")),
                rs.getString("status"),
                rs.getLong("amount_paise"),
                rs.getString("currency"),
                rs.getObject("source_account_id", UUID.class),
                rs.getObject("destination_account_id", UUID.class),
                rs.getObject("initiated_by_user_id", UUID.class),
                rs.getObject("reverses_transaction_id", UUID.class),
                rs.getString("description"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }
}
