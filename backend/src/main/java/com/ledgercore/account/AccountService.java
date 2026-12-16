package com.ledgercore.account;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.audit.AuditAction;
import com.ledgercore.audit.AuditService;
import com.ledgercore.common.exception.BusinessRuleException;
import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.common.sql.SqlErrors;
import com.ledgercore.user.Role;
import com.ledgercore.user.User;
import com.ledgercore.user.UserRepository;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    public static final String SYSTEM_ACCOUNT_IMMUTABLE = "SYSTEM_ACCOUNT_IMMUTABLE";
    public static final String ACCOUNT_CLOSED = "ACCOUNT_CLOSED";
    public static final String ACCOUNT_BALANCE_NOT_ZERO = "ACCOUNT_BALANCE_NOT_ZERO";
    public static final String USER_NOT_ELIGIBLE = "USER_NOT_ELIGIBLE";

    static final int MAX_NUMBER_ATTEMPTS = 5;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));

    private final AccountRepository accounts;
    private final UserRepository users;
    private final AccountAccessService access;
    private final AccountNumberGenerator numberGenerator;
    private final AuditService audit;
    private final TransactionTemplate tx;

    public AccountService(AccountRepository accounts, UserRepository users, AccountAccessService access,
                          AccountNumberGenerator numberGenerator, AuditService audit,
                          PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.users = users;
        this.access = access;
        this.numberGenerator = numberGenerator;
        this.audit = audit;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * Opens an INR account for the caller. A random number can collide with an existing one; after a
     * unique violation PostgreSQL aborts the whole transaction, so each attempt runs in its OWN
     * transaction (hence {@link TransactionTemplate}, not {@code @Transactional} on this method).
     */
    public Account create(UUID userId) {
        for (int attempt = 1; attempt <= MAX_NUMBER_ATTEMPTS; attempt++) {
            String number = numberGenerator.next();
            try {
                return tx.execute(status -> {
                    User owner = users.findById(userId)
                            .orElseThrow(() -> new ResourceNotFoundException("User not found."));
                    // The token may outlive a role or enabled change; the DB trigger (LC008) is the backstop.
                    if (owner.getRole() != Role.USER || !owner.isEnabled()) {
                        throw new BusinessRuleException(USER_NOT_ELIGIBLE,
                                "Only enabled customer users can open accounts.");
                    }
                    return accounts.saveAndFlush(Account.newCustomerAccount(userId, number));
                });
            } catch (DataIntegrityViolationException e) {
                if (!SqlErrors.isUniqueViolation(e, "accounts_account_number_uq")) {
                    throw e;
                }
                log.warn("Account number collision on attempt {}; retrying", attempt);
            }
        }
        throw new IllegalStateException("Could not generate a unique account number after "
                + MAX_NUMBER_ATTEMPTS + " attempts");
    }

    @Transactional(readOnly = true)
    public Page<Account> listMine(UUID userId, int page, int size) {
        return accounts.findByOwnerUserId(userId, PageRequest.of(page, size, NEWEST_FIRST));
    }

    @Transactional(readOnly = true)
    public Account getMine(UUID accountId, UUID userId) {
        return access.requireOwned(accountId, userId);
    }

    @Transactional(readOnly = true)
    public Page<Account> search(AccountStatus status, AccountType type, int page, int size) {
        return accounts.search(status, type, PageRequest.of(page, size, NEWEST_FIRST));
    }

    /**
     * Admin status change. Rules:
     * <ul>
     *   <li>SYSTEM accounts can't change status (422; the DB trigger raises LC008 as a backstop).</li>
     *   <li>CLOSED is final, and only a zero-balance account can be closed (decision D18).</li>
     *   <li>Setting the current status again is a no-op (and is not audited).</li>
     * </ul>
     * A real change writes an {@code ACCOUNT_STATUS_CHANGED} audit row (from, to) in the SAME
     * transaction: the status and its audit trail commit or roll back together.
     */
    @Transactional
    public Account changeStatus(UUID accountId, AccountStatus newStatus, UUID adminUserId) {
        Account account = accounts.findById(accountId).orElseThrow(AccountAccessService::notFound);
        if (account.isSystem()) {
            throw new BusinessRuleException(SYSTEM_ACCOUNT_IMMUTABLE, "System account status cannot be changed.");
        }
        if (account.getStatus() == newStatus) {
            return account;
        }
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new BusinessRuleException(ACCOUNT_CLOSED, "A closed account cannot be reopened.");
        }
        if (newStatus == AccountStatus.CLOSED && account.getBalancePaise() != 0) {
            throw new BusinessRuleException(ACCOUNT_BALANCE_NOT_ZERO, "Only an account with zero balance can be closed.");
        }
        AccountStatus from = account.getStatus();
        account.changeStatus(newStatus);
        // Flush now so a concurrent change (optimistic lock on version) fails inside this call.
        accounts.flush();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("from", from.name());
        details.put("to", newStatus.name());
        audit.record(adminUserId, AuditAction.ACCOUNT_STATUS_CHANGED, "ACCOUNT", accountId, details);
        return account;
    }
}
