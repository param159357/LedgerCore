package com.ledgercore.ledger.deposit;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ledgercore.auth.security.CurrentUser;
import com.ledgercore.common.exception.BusinessRuleException;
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

    /** C7: 1–100 characters of {@code [A-Za-z0-9_-]}. */
    public static final String IDEMPOTENCY_KEY_PATTERN = "[A-Za-z0-9_-]{1,100}";

    private final DepositService deposits;

    public AdminDepositController(DepositService deposits) {
        this.deposits = deposits;
    }

    @PostMapping
    @Operation(summary = "Fund a customer account from SYS_FUNDING (requires Idempotency-Key)")
    public ResponseEntity<TransactionResponse> deposit(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = IDEMPOTENCY_KEY_PATTERN) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        return switch (deposits.deposit(CurrentUser.id(jwt), request, idempotencyKey)) {
            case DepositResult.Posted posted -> ResponseEntity
                    .created(URI.create("/api/v1/transactions/" + posted.transaction().id()))
                    .body(posted.transaction());
            // Already committed with its audit row; thrown here only to reuse the ProblemDetail format.
            case DepositResult.Rejected rejected -> throw new BusinessRuleException(rejected.code(), rejected.message());
        };
    }
}
