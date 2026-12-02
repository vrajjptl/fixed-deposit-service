package com.banking.fd.dto;

import java.math.BigDecimal;

public record CreateDepositRequest(
        String customerRef,
        String sourceAccount,
        BigDecimal amount,
        Integer tenureMonths
) {
}
