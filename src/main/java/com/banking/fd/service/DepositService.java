package com.banking.fd.service;

import com.banking.fd.connector.BankConnectionException;
import com.banking.fd.connector.BankConnector;
import com.banking.fd.connector.BankCreateRequest;
import com.banking.fd.connector.BankTimeoutException;
import com.banking.fd.connector.BankTransactionResponse;
import com.banking.fd.connector.BankUnavailableException;
import com.banking.fd.connector.DepositNotFoundException;
import com.banking.fd.connector.DuplicateTransactionException;
import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.DepositResponse;
import com.banking.fd.dto.DepositStatus;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class DepositService {

    private final BankConnector bankConnector;
    private final TransactionRefGenerator refGenerator;
    private final AccountMasker accountMasker;
    private final DepositRequestValidator validator;

    public DepositService(
            BankConnector bankConnector,
            TransactionRefGenerator refGenerator,
            AccountMasker accountMasker,
            DepositRequestValidator validator
    ) {
        this.bankConnector = bankConnector;
        this.refGenerator = refGenerator;
        this.accountMasker = accountMasker;
        this.validator = validator;
    }

    public DepositResponse createDeposit(String idempotencyKey, String clientId, CreateDepositRequest request) {
        String transactionRef = (idempotencyKey != null && !idempotencyKey.isBlank()
                && clientId != null && !clientId.isBlank())
                ? refGenerator.generate(clientId, idempotencyKey)
                : null;

        validator.validate(idempotencyKey, clientId, request, transactionRef);

        String maskedAccount = accountMasker.mask(request.sourceAccount());

        Optional<BankTransactionResponse> existing = findExistingBeforeCreate(transactionRef);
        if (existing.isPresent()) {
            return toDepositResponse(existing.get(), maskedAccount);
        }

        BankCreateRequest bankRequest = new BankCreateRequest(
                transactionRef,
                request.customerRef(),
                request.sourceAccount(),
                request.amount(),
                request.tenureMonths()
        );

        try {
            BankTransactionResponse created = bankConnector.createDeposit(bankRequest);
            return toDepositResponse(created, maskedAccount);
        } catch (BankTimeoutException ex) {
            return new DepositResponse(transactionRef, DepositStatus.PENDING, null, null, maskedAccount);
        } catch (DuplicateTransactionException ex) {
            return resolveDuplicateTransaction(transactionRef, maskedAccount);
        } catch (BankConnectionException | BankUnavailableException ex) {
            throw new BankUnavailableException(transactionRef, "Bank system is unavailable", ex);
        }
    }

    public DepositResponse getDeposit(String transactionRef) {
        try {
            BankTransactionResponse response = bankConnector.findTransaction(transactionRef)
                    .orElseThrow(() -> new DepositNotFoundException(transactionRef));
            return toDepositResponse(response, null);
        } catch (BankTimeoutException | BankConnectionException | BankUnavailableException ex) {
            throw new BankUnavailableException(transactionRef, "Bank system is unavailable", ex);
        }
    }

    private Optional<BankTransactionResponse> findExistingBeforeCreate(String transactionRef) {
        try {
            return bankConnector.findTransactionBeforeCreate(transactionRef);
        } catch (BankTimeoutException | BankConnectionException | BankUnavailableException ex) {
            throw new BankUnavailableException(transactionRef, "Bank system is unavailable", ex);
        }
    }

    private DepositResponse resolveDuplicateTransaction(String transactionRef, String maskedAccount) {
        try {
            return bankConnector.findTransaction(transactionRef)
                    .map(response -> toDepositResponse(response, maskedAccount))
                    .orElseGet(() -> new DepositResponse(transactionRef, DepositStatus.PENDING, null, null, maskedAccount));
        } catch (BankTimeoutException | BankConnectionException | BankUnavailableException ex) {
            return new DepositResponse(transactionRef, DepositStatus.PENDING, null, null, maskedAccount);
        }
    }

    private DepositResponse toDepositResponse(BankTransactionResponse response, String maskedAccount) {
        DepositStatus status = DepositStatus.valueOf(response.status());
        return new DepositResponse(
                response.transactionRef(),
                status,
                response.fdAccountNumber(),
                response.reason(),
                maskedAccount
        );
    }
}
