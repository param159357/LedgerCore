package com.ledgercore.ledger;

import java.util.UUID;

import com.ledgercore.account.AccountStatus;
import com.ledgercore.account.AccountType;

/** An account row as read under {@code SELECT ... FOR UPDATE}: its values can't change until COMMIT. */
public record LockedAccount(UUID id, AccountType type, String systemCode, UUID ownerUserId, String currency,
                            AccountStatus status, long balancePaise, boolean allowNegative) {
}
