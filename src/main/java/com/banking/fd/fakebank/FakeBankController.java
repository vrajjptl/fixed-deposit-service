package com.banking.fd.fakebank;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/fake-bank")
public class FakeBankController {

    private static final BigDecimal REJECT_AMOUNT = BigDecimal.valueOf(13);
    private static final BigDecimal DOWN_AMOUNT = BigDecimal.valueOf(500);
    private static final BigDecimal SLOW_AMOUNT = BigDecimal.valueOf(999);
    private static final long SLOW_DELAY_MS = 5000L;

    private final FakeBankStore store;

    public FakeBankController(FakeBankStore store) {
        this.store = store;
    }

    @PostMapping("/fd")
    public ResponseEntity<?> createFd(@RequestBody FakeBankCreateRequest request) {
        store.incrementCreateCalls();

        if (request.amount() != null && request.amount().compareTo(DOWN_AMOUNT) == 0) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        FakeBankTransactionResponse response;
        if (request.amount() != null && request.amount().compareTo(REJECT_AMOUNT) == 0) {
            response = new FakeBankTransactionResponse(
                    request.transactionRef(),
                    "FAILED",
                    null,
                    "INSUFFICIENT_FUNDS"
            );
        } else {
            response = new FakeBankTransactionResponse(
                    request.transactionRef(),
                    "SUCCESS",
                    store.nextFdAccountNumber(),
                    null
            );
        }

        if (!store.recordIfAbsent(response)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new FakeBankErrorResponse("DUPLICATE_TRANSACTION"));
        }

        if (request.amount() != null && request.amount().compareTo(SLOW_AMOUNT) == 0) {
            try {
                Thread.sleep(SLOW_DELAY_MS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/transactions/{transactionRef}")
    public ResponseEntity<?> getTransaction(@PathVariable String transactionRef) {
        return store.find(transactionRef)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new FakeBankErrorResponse("NOT_FOUND")));
    }
}
