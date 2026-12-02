package com.banking.fd.dto;

import java.util.List;

public record ErrorResponse(
        String reasonCode,
        String message,
        RejectType rejectType,
        String transactionRef,
        List<ErrorDetail> errors
) {
}
