package com.banking.fd.connector;

public class DepositNotFoundException extends RuntimeException {

    private final String transactionRef;

    public DepositNotFoundException(String transactionRef) {
        super("Deposit transaction not found: " + transactionRef);
        this.transactionRef = transactionRef;
    }

    public String getTransactionRef() {
        return transactionRef;
    }
}
