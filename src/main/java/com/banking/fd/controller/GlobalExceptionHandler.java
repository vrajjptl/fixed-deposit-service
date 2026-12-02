package com.banking.fd.controller;

import com.banking.fd.connector.BankUnavailableException;
import com.banking.fd.connector.DepositNotFoundException;
import com.banking.fd.dto.ErrorResponse;
import com.banking.fd.dto.RejectType;
import com.banking.fd.service.DepositValidationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DepositValidationException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            DepositValidationException ex,
            HttpServletRequest request
    ) {
        String reasonCode = "VALIDATION_ERROR";
        RequestLogContext.update(request, ex.getTransactionRef(), reasonCode, null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(
                        reasonCode,
                        ex.getMessage(),
                        RejectType.HARD,
                        ex.getTransactionRef(),
                        ex.getErrors()
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        String reasonCode = "INVALID_REQUEST";
        RequestLogContext.update(request, null, reasonCode, null);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(
                        reasonCode,
                        "Malformed request payload",
                        RejectType.HARD,
                        null,
                        List.of()
                ));
    }

    @ExceptionHandler(DepositNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            DepositNotFoundException ex,
            HttpServletRequest request
    ) {
        String reasonCode = "NOT_FOUND";
        RequestLogContext.update(request, ex.getTransactionRef(), reasonCode, null);
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(
                        reasonCode,
                        ex.getMessage(),
                        RejectType.HARD,
                        ex.getTransactionRef(),
                        List.of()
                ));
    }

    @ExceptionHandler(BankUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleBankUnavailable(
            BankUnavailableException ex,
            HttpServletRequest request
    ) {
        String reasonCode = "BANK_UNAVAILABLE";
        RequestLogContext.update(request, ex.getTransactionRef(), reasonCode, null);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorResponse(
                        reasonCode,
                        "Bank system is unavailable",
                        RejectType.SOFT,
                        ex.getTransactionRef(),
                        List.of()
                ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unexpected error processing request", ex);
        String reasonCode = "INTERNAL_ERROR";
        RequestLogContext.update(request, null, reasonCode, null);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse(
                        reasonCode,
                        "An unexpected error occurred",
                        RejectType.SOFT,
                        null,
                        List.of()
                ));
    }
}
