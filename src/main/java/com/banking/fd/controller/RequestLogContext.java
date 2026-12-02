package com.banking.fd.controller;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestLogContext {

    public static final String ATTRIBUTE_NAME = RequestLogContext.class.getName();

    private String transactionRef;
    private String outcome;
    private String maskedAccount;

    public static void update(
            HttpServletRequest request,
            String transactionRef,
            String outcome,
            String maskedAccount
    ) {
        Object attr = request.getAttribute(ATTRIBUTE_NAME);
        if (attr instanceof RequestLogContext context) {
            context.transactionRef = transactionRef;
            context.outcome = outcome;
            context.maskedAccount = maskedAccount;
        }
    }

    public String getTransactionRef() {
        return transactionRef != null ? transactionRef : "none";
    }

    public String getOutcome() {
        return outcome != null ? outcome : "UNKNOWN";
    }

    public String getMaskedAccount() {
        return maskedAccount;
    }
}
