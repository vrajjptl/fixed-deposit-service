package com.banking.fd.controller;

import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.DepositResponse;
import com.banking.fd.dto.DepositStatus;
import com.banking.fd.service.DepositService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/deposits")
public class DepositController {

    private final DepositService depositService;

    public DepositController(DepositService depositService) {
        this.depositService = depositService;
    }

    @PostMapping
    public ResponseEntity<DepositResponse> createDeposit(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Client-Id", required = false) String clientId,
            @RequestBody CreateDepositRequest request,
            HttpServletRequest servletRequest
    ) {
        DepositResponse response = depositService.createDeposit(idempotencyKey, clientId, request);
        RequestLogContext.update(
                servletRequest,
                response.transactionRef(),
                response.status().name(),
                response.maskedSourceAccount()
        );
        HttpStatus status = response.status() == DepositStatus.PENDING ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{transactionRef}")
    public ResponseEntity<DepositResponse> getDeposit(
            @PathVariable String transactionRef,
            HttpServletRequest servletRequest
    ) {
        DepositResponse response = depositService.getDeposit(transactionRef);
        RequestLogContext.update(
                servletRequest,
                response.transactionRef(),
                response.status().name(),
                response.maskedSourceAccount()
        );
        return ResponseEntity.ok(response);
    }
}
