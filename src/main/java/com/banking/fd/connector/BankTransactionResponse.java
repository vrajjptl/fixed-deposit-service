package com.banking.fd.connector;

public record BankTransactionResponse(
        String transactionRef,
        String status,
        String fdAccountNumber,
        String reason
) {
}
