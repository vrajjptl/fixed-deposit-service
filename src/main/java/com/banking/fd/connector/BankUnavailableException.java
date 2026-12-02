package com.banking.fd.connector;

public class BankUnavailableException extends RuntimeException {

    private final String transactionRef;

    public BankUnavailableException(String message) {
        super(message);
        this.transactionRef = null;
    }

    public BankUnavailableException(String message, Throwable cause) {
        super(message, cause);
        this.transactionRef = null;
    }

    public BankUnavailableException(String transactionRef, String message, Throwable cause) {
        super(message, cause);
        this.transactionRef = transactionRef;
    }

    public String getTransactionRef() {
        return transactionRef;
    }
}
