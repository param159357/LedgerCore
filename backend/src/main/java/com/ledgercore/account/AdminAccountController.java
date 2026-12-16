package com.ledgercore.account;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ledgercore.account.dto.AdminAccountResponse;
import com.ledgercore.account.dto.ChangeStatusRequest;
import com.ledgercore.auth.security.CurrentUser;
import com.ledgercore.common.web.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Admin account management. ROLE_ADMIN is required by the URL rule on {@code /api/v1/admin/**}. */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@Tag(name = "Admin: accounts")
public class AdminAccountController {

    private final AccountService accountService;

    public AdminAccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    @Operation(summary = "All accounts, optionally filtered by status and type")
    public PageResponse<AdminAccountResponse> list(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) AccountType type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResponse.MAX_PAGE_SIZE) int size) {
        return PageResponse.of(accountService.search(status, type, page, size), AdminAccountResponse::from);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change an account's status (ACTIVE / FROZEN / CLOSED); audited")
    public AdminAccountResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                             @Valid @RequestBody ChangeStatusRequest request) {
        return AdminAccountResponse.from(accountService.changeStatus(id, request.status(), CurrentUser.id(jwt)));
    }
}
