package com.banking.fd.fakebank;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

@Component
public class FakeBankStore {

    private final ConcurrentHashMap<String, FakeBankTransactionResponse> transactions = new ConcurrentHashMap<>();
    private final AtomicLong accountSequence = new AtomicLong(9000001234L);
    private final AtomicInteger createCalls = new AtomicInteger(0);
    private final AtomicInteger statusCalls = new AtomicInteger(0);

    public Optional<FakeBankTransactionResponse> find(String transactionRef) {
        statusCalls.incrementAndGet();
        return Optional.ofNullable(transactions.get(transactionRef));
    }

    public boolean recordIfAbsent(FakeBankTransactionResponse response) {
        return transactions.putIfAbsent(response.transactionRef(), response) == null;
    }

    public int incrementCreateCalls() {
        return createCalls.incrementAndGet();
    }

    public String nextFdAccountNumber() {
        return "FD" + accountSequence.getAndIncrement();
    }

    public int getCreateCalls() {
        return createCalls.get();
    }

    public int getStatusCalls() {
        return statusCalls.get();
    }

    public int getTransactionCount() {
        return transactions.size();
    }

    public void reset() {
        transactions.clear();
        accountSequence.set(9000001234L);
        createCalls.set(0);
        statusCalls.set(0);
    }
}
