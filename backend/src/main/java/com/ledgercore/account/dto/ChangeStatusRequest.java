package com.ledgercore.account.dto;

import com.ledgercore.account.AccountStatus;

import jakarta.validation.constraints.NotNull;

public record ChangeStatusRequest(@NotNull AccountStatus status) {
}
