package com.banking.fd.service;

import com.banking.fd.config.DepositProperties;
import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.ErrorDetail;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class DepositRequestValidator {

    private static final Pattern ACCOUNT_PATTERN = Pattern.compile("^\\d{9,18}$");
    private static final int MIN_TENURE_MONTHS = 6;
    private static final int MAX_TENURE_MONTHS = 60;

    private final DepositProperties depositProperties;

    public DepositRequestValidator(DepositProperties depositProperties) {
        this.depositProperties = depositProperties;
    }

    public void validate(
            String idempotencyKey,
            String clientId,
            CreateDepositRequest request,
            String transactionRef
    ) {
        List<ErrorDetail> errors = new ArrayList<>();

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            errors.add(new ErrorDetail("Idempotency-Key", "Idempotency-Key header is required"));
        }
        if (clientId == null || clientId.isBlank()) {
            errors.add(new ErrorDetail("X-Client-Id", "X-Client-Id header is required"));
        }

        if (request == null) {
            errors.add(new ErrorDetail("request", "Request body is required"));
            throw new DepositValidationException(errors, transactionRef);
        }

        if (request.customerRef() == null || request.customerRef().isBlank()) {
            errors.add(new ErrorDetail("customerRef", "customerRef is required"));
        }

        if (request.sourceAccount() == null || !ACCOUNT_PATTERN.matcher(request.sourceAccount()).matches()) {
            errors.add(new ErrorDetail("sourceAccount", "sourceAccount must be 9 to 18 digits"));
        }

        if (!isValidAmount(request.amount())) {
            errors.add(new ErrorDetail(
                    "amount",
                    "amount must be a whole number of at least " + depositProperties.minAmount()
            ));
        }

        if (request.tenureMonths() == null
                || request.tenureMonths() < MIN_TENURE_MONTHS
                || request.tenureMonths() > MAX_TENURE_MONTHS) {
            errors.add(new ErrorDetail("tenureMonths", "tenureMonths must be between 6 and 60"));
        }

        if (!errors.isEmpty()) {
            throw new DepositValidationException(errors, transactionRef);
        }
    }

    private boolean isValidAmount(BigDecimal amount) {
        if (amount == null) {
            return false;
        }
        if (amount.stripTrailingZeros().scale() > 0) {
            return false;
        }
        return amount.compareTo(BigDecimal.valueOf(depositProperties.minAmount())) >= 0;
    }
}
