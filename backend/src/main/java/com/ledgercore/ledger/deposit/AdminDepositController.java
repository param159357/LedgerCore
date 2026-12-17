package com.ledgercore.ledger.deposit;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ledgercore.auth.security.CurrentUser;
import com.ledgercore.common.web.IdempotencyKey;
import com.ledgercore.ledger.dto.TransactionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

/** {@code POST /api/v1/admin/deposits} (ROLE_ADMIN via the {@code /api/v1/admin/**} URL rule). */
@RestController
@RequestMapping("/api/v1/admin/deposits")
@Tag(name = "Admin: deposits")
public class AdminDepositController {

    private final DepositService deposits;

    public AdminDepositController(DepositService deposits) {
        this.deposits = deposits;
    }

    @PostMapping
    @Operation(summary = "Fund a customer account from SYS_FUNDING (requires Idempotency-Key)")
    public ResponseEntity<TransactionResponse> deposit(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(IdempotencyKey.HEADER) @Pattern(regexp = IdempotencyKey.PATTERN) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        return deposits.deposit(CurrentUser.id(jwt), request, idempotencyKey).toResponse();
    }
}
