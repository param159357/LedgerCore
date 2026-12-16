package com.ledgercore.ledger;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ledgercore.common.exception.ResourceNotFoundException;
import com.ledgercore.ledger.dto.TransactionResponse;

/**
 * Reads one transaction with its legs. An ADMIN may read any; a USER only one that touches an account
 * they own. "Doesn't exist" and "not yours" give the same 404 (D11).
 */
@Service
public class TransactionQueryService {

    private final LedgerRepository repository;

    public TransactionQueryService(LedgerRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public TransactionResponse get(UUID transactionId, UUID userId, boolean admin) {
        TransactionView txn = repository.findTransaction(transactionId)
                .filter(t -> admin || repository.isParty(t.id(), userId))
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found."));
        return TransactionResponse.from(txn, repository.findEntries(txn.id()));
    }
}
