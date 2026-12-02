package com.banking.fd.connector;

public class DuplicateTransactionException extends RuntimeException {

    private final String transactionRef;

    public DuplicateTransactionException(String transactionRef, Throwable cause) {
        super("Duplicate transaction reference: " + transactionRef, cause);
        this.transactionRef = transactionRef;
    }

    public String getTransactionRef() {
        return transactionRef;
    }
}
