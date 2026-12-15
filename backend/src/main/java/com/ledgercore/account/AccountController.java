package com.ledgercore.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ledgercore.account.dto.AccountResponse;
import com.ledgercore.account.dto.BalanceResponse;
import com.ledgercore.auth.security.CurrentUser;
import com.ledgercore.common.web.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Customer accounts. The owner is ALWAYS the user in the JWT; no endpoint accepts a user ID.
 * Ownership of a specific account is checked by {@link AccountAccessService}.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Open an INR account for the current user")
    public AccountResponse create(@AuthenticationPrincipal Jwt jwt) {
        return AccountResponse.from(accountService.create(CurrentUser.id(jwt)));
    }

    @GetMapping
    @Operation(summary = "My accounts, newest first")
    public PageResponse<AccountResponse> listMine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) int size) {
        return PageResponse.of(accountService.listMine(CurrentUser.id(jwt), page, size), AccountResponse::from);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One of my accounts (404 if it isn't mine)")
    public AccountResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return AccountResponse.from(accountService.getMine(id, CurrentUser.id(jwt)));
    }

    @GetMapping("/{id}/balance")
    @Operation(summary = "Balance of one of my accounts (404 if it isn't mine)")
    public BalanceResponse balance(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return BalanceResponse.from(accountService.getMine(id, CurrentUser.id(jwt)));
    }
}
