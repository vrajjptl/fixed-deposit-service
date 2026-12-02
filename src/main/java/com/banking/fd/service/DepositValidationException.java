package com.banking.fd.service;

import com.banking.fd.dto.ErrorDetail;
import java.util.List;

public class DepositValidationException extends RuntimeException {

    private final List<ErrorDetail> errors;
    private final String transactionRef;

    public DepositValidationException(List<ErrorDetail> errors, String transactionRef) {
        super("Validation failed");
        this.errors = List.copyOf(errors);
        this.transactionRef = transactionRef;
    }

    public List<ErrorDetail> getErrors() {
        return errors;
    }

    public String getTransactionRef() {
        return transactionRef;
    }
}
