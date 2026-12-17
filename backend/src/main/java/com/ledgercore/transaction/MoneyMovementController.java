package com.ledgercore.transaction;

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

/** {@code POST /transfers} and {@code POST /withdrawals} (ROLE_USER). The acting user always comes from the JWT. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Transfers and withdrawals")
public class MoneyMovementController {

    private final TransferFacade facade;

    public MoneyMovementController(TransferFacade facade) {
        this.facade = facade;
    }

    @PostMapping("/transfers")
    @Operation(summary = "Transfer from one of my accounts to any customer account (requires Idempotency-Key)")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(IdempotencyKey.HEADER) @Pattern(regexp = IdempotencyKey.PATTERN) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        return facade.transfer(CurrentUser.id(jwt), request, idempotencyKey).toResponse();
    }

    @PostMapping("/withdrawals")
    @Operation(summary = "Withdraw from one of my accounts to SYS_PAYOUT (requires Idempotency-Key)")
    public ResponseEntity<TransactionResponse> withdraw(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(IdempotencyKey.HEADER) @Pattern(regexp = IdempotencyKey.PATTERN) String idempotencyKey,
            @Valid @RequestBody WithdrawalRequest request) {
        return facade.withdraw(CurrentUser.id(jwt), request, idempotencyKey).toResponse();
    }
}
