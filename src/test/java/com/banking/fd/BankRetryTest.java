package com.banking.fd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.banking.fd.client.BankHttpClient;
import com.banking.fd.connector.BankConnectionException;
import com.banking.fd.connector.BankConnector;
import com.banking.fd.connector.BankTimeoutException;
import com.banking.fd.connector.BankTransactionResponse;
import com.banking.fd.connector.BankUnavailableException;
import com.banking.fd.connector.DuplicateTransactionException;
import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.DepositResponse;
import com.banking.fd.dto.DepositStatus;
import com.banking.fd.service.DepositService;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class BankRetryTest {

    @MockitoBean
    private BankHttpClient bankHttpClient;

    @Autowired
    private DepositService depositService;

    @Autowired
    private BankConnector bankConnector;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void setUp() {
        circuitBreakerRegistry.circuitBreaker("bankApi").reset();
    }

    @Test
    void statusReadRetriesOnceOnConnectionFailureAndSucceeds() {
        String ref = "FD1234567890abcdef12";
        BankTransactionResponse expected = new BankTransactionResponse(ref, "SUCCESS", "FD9000001234", null);

        when(bankHttpClient.findTransaction(ref))
                .thenThrow(new BankConnectionException("Connection refused", new ConnectException("refused")))
                .thenReturn(Optional.of(expected));

        DepositResponse response = depositService.getDeposit(ref);

        assertThat(response.status()).isEqualTo(DepositStatus.SUCCESS);
        assertThat(response.fdAccountNumber()).isEqualTo("FD9000001234");
        verify(bankHttpClient, times(2)).findTransaction(ref);
    }

    @Test
    void statusReadRetriesAtMostOnceWhenConnectionContinuesFailing() {
        String ref = "FD1234567890abcdef34";

        when(bankHttpClient.findTransaction(ref))
                .thenThrow(new BankConnectionException("Connection refused", new ConnectException("refused")));

        assertThatThrownBy(() -> bankConnector.findTransaction(ref))
                .isInstanceOf(BankConnectionException.class);

        verify(bankHttpClient, times(2)).findTransaction(ref);
    }

    @Test
    void createDepositIsNeverRetriedOnConnectionFailureOrTimeout() {
        when(bankHttpClient.findTransaction(any())).thenReturn(Optional.empty());
        when(bankHttpClient.createDeposit(any()))
                .thenThrow(new BankConnectionException("Connection reset", new ConnectException("reset")));

        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", "501234567890", BigDecimal.valueOf(25000), 12);

        assertThatThrownBy(() -> depositService.createDeposit("key-conn-fail", "novio", request))
                .isInstanceOf(BankUnavailableException.class);

        verify(bankHttpClient, times(1)).createDeposit(any());
    }

    @Test
    void createDepositIsNeverRetriedOnTimeoutAndReturnsPending() {
        when(bankHttpClient.findTransaction(any())).thenReturn(Optional.empty());
        when(bankHttpClient.createDeposit(any()))
                .thenThrow(new BankTimeoutException("Read timed out", new SocketTimeoutException("read timeout")));

        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", "501234567890", BigDecimal.valueOf(25000), 12);

        DepositResponse response = depositService.createDeposit("key-timeout", "novio", request);

        assertThat(response.status()).isEqualTo(DepositStatus.PENDING);
        verify(bankHttpClient, times(1)).createDeposit(any());
    }

    @Test
    void concurrentDuplicate409ResolvesViaStatusLookup() {
        String expectedRef = "FD9b1963c207cf312ba0";
        BankTransactionResponse bankResponse = new BankTransactionResponse(
                expectedRef, "SUCCESS", "FD9000009999", null);

        when(bankHttpClient.findTransaction(any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(bankResponse));
        when(bankHttpClient.createDeposit(any()))
                .thenThrow(new DuplicateTransactionException(expectedRef, new RuntimeException("409")));

        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", "501234567890", BigDecimal.valueOf(25000), 12);

        DepositResponse response = depositService.createDeposit("key-race", "novio", request);

        assertThat(response.status()).isEqualTo(DepositStatus.SUCCESS);
        assertThat(response.fdAccountNumber()).isEqualTo("FD9000009999");
        verify(bankHttpClient, times(1)).createDeposit(any());
        verify(bankHttpClient, times(2)).findTransaction(any());
    }
}
