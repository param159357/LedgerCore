package com.ledgercore.transaction;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ledgercore.auth.security.CurrentUser;
import com.ledgercore.common.web.PageResponse;
import com.ledgercore.ledger.TransactionType;
import com.ledgercore.transaction.dto.AccountTransactionResponse;
import com.ledgercore.transaction.dto.AdminTransactionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@Tag(name = "Transaction history")
public class TransactionHistoryController {

    private final TransactionHistoryService history;

    public TransactionHistoryController(TransactionHistoryService history) {
        this.history = history;
    }

    @GetMapping("/api/v1/accounts/{id}/transactions")
    @Operation(summary = "My account's transactions, newest first, with direction (404 if not mine)")
    public PageResponse<AccountTransactionResponse> accountHistory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) int size) {
        return history.accountHistory(id, CurrentUser.id(jwt), page, size);
    }

    @GetMapping("/api/v1/admin/transactions")
    @Operation(summary = "All transactions, filtered by type, account and [from, to) time range")
    public PageResponse<AdminTransactionResponse> search(
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) int size) {
        return history.search(type, accountId, from, to, page, size);
    }
}
