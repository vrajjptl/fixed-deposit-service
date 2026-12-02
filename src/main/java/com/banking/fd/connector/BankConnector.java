package com.banking.fd.connector;

import com.banking.fd.client.BankHttpClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class BankConnector {

    private static final String CIRCUIT_BREAKER_NAME = "bankApi";
    private static final String STATUS_RETRY_NAME = "bankStatusRead";

    private final BankHttpClient bankHttpClient;
    private final CircuitBreaker circuitBreaker;
    private final Retry statusRetry;

    public BankConnector(
            BankHttpClient bankHttpClient,
            CircuitBreakerRegistry circuitBreakerRegistry,
            RetryRegistry retryRegistry
    ) {
        this.bankHttpClient = bankHttpClient;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_NAME);
        this.statusRetry = retryRegistry.retry(STATUS_RETRY_NAME);
    }

    public Optional<BankTransactionResponse> findTransaction(String transactionRef) {
        return statusRetry.executeSupplier(() -> executeStatusCheck(transactionRef, false));
    }

    public Optional<BankTransactionResponse> findTransactionBeforeCreate(String transactionRef) {
        return statusRetry.executeSupplier(() -> executeStatusCheck(transactionRef, true));
    }

    public BankTransactionResponse createDeposit(BankCreateRequest request) {
        if (!circuitBreaker.tryAcquirePermission()) {
            throw new BankUnavailableException("Circuit breaker is open");
        }
        long start = System.nanoTime();
        try {
            BankTransactionResponse response = bankHttpClient.createDeposit(request);
            circuitBreaker.onSuccess(System.nanoTime() - start, TimeUnit.NANOSECONDS);
            return response;
        } catch (DuplicateTransactionException ex) {
            circuitBreaker.onSuccess(System.nanoTime() - start, TimeUnit.NANOSECONDS);
            throw ex;
        } catch (RuntimeException ex) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, ex);
            throw ex;
        }
    }

    private Optional<BankTransactionResponse> executeStatusCheck(String transactionRef, boolean releaseOnNotFound) {
        if (!circuitBreaker.tryAcquirePermission()) {
            throw new BankUnavailableException("Circuit breaker is open");
        }
        long start = System.nanoTime();
        try {
            Optional<BankTransactionResponse> result = bankHttpClient.findTransaction(transactionRef);
            long elapsed = System.nanoTime() - start;
            if (result.isEmpty() && releaseOnNotFound) {
                circuitBreaker.releasePermission();
            } else {
                circuitBreaker.onSuccess(elapsed, TimeUnit.NANOSECONDS);
            }
            return result;
        } catch (RuntimeException ex) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, ex);
            throw ex;
        }
    }
}
