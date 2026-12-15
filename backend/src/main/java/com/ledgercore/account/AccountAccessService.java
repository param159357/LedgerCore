package com.ledgercore.account;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.common.exception.ResourceNotFoundException;

/**
 * The single ownership check for customer account access (C10). "Doesn't exist" and "exists but is
 * someone else's" produce the SAME 404 (decision D11), so the API never confirms that an account ID
 * exists. This is the defence against IDOR: guessing another account's ID gets you nothing.
 */
@Service
public class AccountAccessService {

    private final AccountRepository accounts;

    public AccountAccessService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Account requireOwned(UUID accountId, UUID userId) {
        return accounts.findById(accountId)
                .filter(a -> a.isOwnedBy(userId))
                .orElseThrow(AccountAccessService::notFound);
    }

    static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Account not found.");
    }
}
