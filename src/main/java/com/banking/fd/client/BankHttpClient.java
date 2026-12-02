package com.banking.fd.client;

import com.banking.fd.connector.BankConnectionException;
import com.banking.fd.connector.BankCreateRequest;
import com.banking.fd.connector.BankTimeoutException;
import com.banking.fd.connector.BankTransactionResponse;
import com.banking.fd.connector.BankUnavailableException;
import com.banking.fd.connector.DuplicateTransactionException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class BankHttpClient {

    private final RestClient bankRestClient;

    public BankHttpClient(RestClient bankRestClient) {
        this.bankRestClient = bankRestClient;
    }

    public Optional<BankTransactionResponse> findTransaction(String transactionRef) {
        try {
            BankTransactionResponse response = bankRestClient.get()
                    .uri("/transactions/{transactionRef}", transactionRef)
                    .retrieve()
                    .body(BankTransactionResponse.class);
            if (response == null) {
                throw new BankUnavailableException("Empty response from bank status endpoint");
            }
            return Optional.of(response);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (HttpServerErrorException | HttpClientErrorException ex) {
            throw new BankUnavailableException("Bank status call failed with HTTP " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            if (isTimeout(ex)) {
                throw new BankTimeoutException("Bank status call timed out", ex);
            }
            throw new BankConnectionException("Bank connection failed during status check", ex);
        }
    }

    public BankTransactionResponse createDeposit(BankCreateRequest request) {
        try {
            BankTransactionResponse response = bankRestClient.post()
                    .uri("/fd")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(BankTransactionResponse.class);
            if (response == null) {
                throw new BankUnavailableException("Empty response from bank create endpoint");
            }
            return response;
        } catch (HttpClientErrorException.Conflict ex) {
            throw new DuplicateTransactionException(request.transactionRef(), ex);
        } catch (HttpServerErrorException | HttpClientErrorException ex) {
            throw new BankUnavailableException("Bank create call failed with HTTP " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            if (isTimeout(ex)) {
                throw new BankTimeoutException("Bank create call timed out", ex);
            }
            throw new BankConnectionException("Bank connection failed during create", ex);
        }
    }

    private boolean isTimeout(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
