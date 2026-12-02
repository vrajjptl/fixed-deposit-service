package com.banking.fd.dto;

public record DepositResponse(
        String transactionRef,
        DepositStatus status,
        String fdAccountNumber,
        String reasonCode,
        String maskedSourceAccount
) {
}
