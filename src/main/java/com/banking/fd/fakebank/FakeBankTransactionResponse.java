package com.banking.fd.fakebank;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FakeBankTransactionResponse(
        String transactionRef,
        String status,
        String fdAccountNumber,
        String reason
) {
}
