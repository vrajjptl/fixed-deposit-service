package com.banking.fd.connector;

import java.math.BigDecimal;

public record BankCreateRequest(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        BigDecimal amount,
        Integer tenureMonths
) {
}
