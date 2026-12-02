package com.banking.fd;

import static org.assertj.core.api.Assertions.assertThat;

import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.DepositResponse;
import com.banking.fd.dto.DepositStatus;
import com.banking.fd.dto.ErrorDetail;
import com.banking.fd.dto.ErrorResponse;
import com.banking.fd.dto.RejectType;
import com.banking.fd.fakebank.FakeBankStore;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.TestSocketUtils;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ExtendWith(OutputCaptureExtension.class)
class DepositScenariosIntegrationTest {

    private static final int PORT = TestSocketUtils.findAvailableTcpPort();
    private static final String SOURCE_ACCOUNT = "501234567890";
    private static final String MASKED_ACCOUNT = "XXXXXXXX7890";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("bank.client.base-url", () -> "http://localhost:" + PORT + "/fake-bank");
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private FakeBankStore fakeBankStore;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void setUp() {
        fakeBankStore.reset();
        circuitBreakerRegistry.circuitBreaker("bankApi").reset();
    }

    @Test
    void scenario1And2_validRequestAndIdempotentRetry(CapturedOutput output) {
        HttpHeaders headers = standardHeaders("idem-success-1");
        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(25000), 12);

        ResponseEntity<DepositResponse> first = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody()).isNotNull();
        assertThat(first.getBody().status()).isEqualTo(DepositStatus.SUCCESS);
        assertThat(first.getBody().transactionRef()).hasSize(20).startsWith("FD");
        assertThat(first.getBody().fdAccountNumber()).startsWith("FD");
        assertThat(first.getBody().reasonCode()).isNull();
        assertThat(first.getBody().maskedSourceAccount()).isEqualTo(MASKED_ACCOUNT);
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);

        ResponseEntity<DepositResponse> retry = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getBody()).isEqualTo(first.getBody());
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);

        assertNoFullAccountInLogs(output);
        assertThat(output.getOut()).contains(first.getBody().transactionRef(), "outcome=SUCCESS", MASKED_ACCOUNT);
    }

    @Test
    void scenario3_businessRejectionAndIdempotentRetry(CapturedOutput output) {
        HttpHeaders headers = standardHeaders("idem-reject-13");
        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(13), 12);

        ResponseEntity<DepositResponse> first = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody()).isNotNull();
        assertThat(first.getBody().status()).isEqualTo(DepositStatus.FAILED);
        assertThat(first.getBody().reasonCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(first.getBody().fdAccountNumber()).isNull();
        assertThat(first.getBody().maskedSourceAccount()).isEqualTo(MASKED_ACCOUNT);
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);

        ResponseEntity<DepositResponse> retry = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getBody()).isEqualTo(first.getBody());
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);
        assertNoFullAccountInLogs(output);
    }

    @Test
    void scenario4And5_slowBankTimeoutReturnsPendingAndRetryResolvesViaStatus(CapturedOutput output) {
        HttpHeaders headers = standardHeaders("idem-slow-999");
        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(999), 12);

        ResponseEntity<DepositResponse> first = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(first.getBody()).isNotNull();
        assertThat(first.getBody().status()).isEqualTo(DepositStatus.PENDING);
        assertThat(first.getBody().transactionRef()).hasSize(20).startsWith("FD");
        assertThat(first.getBody().fdAccountNumber()).isNull();
        assertThat(first.getBody().maskedSourceAccount()).isEqualTo(MASKED_ACCOUNT);
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);

        ResponseEntity<DepositResponse> retry = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), DepositResponse.class);

        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getBody()).isNotNull();
        assertThat(retry.getBody().status()).isEqualTo(DepositStatus.SUCCESS);
        assertThat(retry.getBody().transactionRef()).isEqualTo(first.getBody().transactionRef());
        assertThat(retry.getBody().fdAccountNumber()).startsWith("FD");
        assertThat(retry.getBody().maskedSourceAccount()).isEqualTo(MASKED_ACCOUNT);
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(1);
        assertThat(fakeBankStore.getTransactionCount()).isEqualTo(1);

        ResponseEntity<DepositResponse> statusLookup = restTemplate.getForEntity(
                "/v1/deposits/" + first.getBody().transactionRef(), DepositResponse.class);

        assertThat(statusLookup.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(statusLookup.getBody()).isNotNull();
        assertThat(statusLookup.getBody().status()).isEqualTo(DepositStatus.SUCCESS);
        assertThat(statusLookup.getBody().fdAccountNumber()).isEqualTo(retry.getBody().fdAccountNumber());
        assertNoFullAccountInLogs(output);
    }

    @Test
    void scenario6And7_bankDownAndCircuitBreakerOpensAfterFiveConsecutiveFailures(CapturedOutput output) {
        for (int i = 1; i <= 5; i++) {
            HttpHeaders headers = standardHeaders("idem-down-" + i);
            CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(500), 12);

            ResponseEntity<ErrorResponse> response = restTemplate.postForEntity(
                    "/v1/deposits", new HttpEntity<>(request, headers), ErrorResponse.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().reasonCode()).isEqualTo("BANK_UNAVAILABLE");
            assertThat(response.getBody().rejectType()).isEqualTo(RejectType.SOFT);
            assertThat(response.getBody().transactionRef()).hasSize(20).startsWith("FD");
        }

        int statusCallsAfterFiveFailures = fakeBankStore.getStatusCalls();
        int createCallsAfterFiveFailures = fakeBankStore.getCreateCalls();

        HttpHeaders sixthHeaders = standardHeaders("idem-open-6");
        CreateDepositRequest validRequest = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(25000), 12);

        ResponseEntity<ErrorResponse> sixth = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(validRequest, sixthHeaders), ErrorResponse.class);

        assertThat(sixth.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(sixth.getBody()).isNotNull();
        assertThat(sixth.getBody().reasonCode()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(sixth.getBody().rejectType()).isEqualTo(RejectType.SOFT);
        assertThat(fakeBankStore.getStatusCalls()).isEqualTo(statusCallsAfterFiveFailures);
        assertThat(fakeBankStore.getCreateCalls()).isEqualTo(createCallsAfterFiveFailures);

        ResponseEntity<Map> actuatorCb = restTemplate.getForEntity("/actuator/circuitbreakers", Map.class);
        assertThat(actuatorCb.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(actuatorCb.getBody()).isNotNull();
        @SuppressWarnings("unchecked")
        Map<String, Object> circuitBreakers = (Map<String, Object>) actuatorCb.getBody().get("circuitBreakers");
        @SuppressWarnings("unchecked")
        Map<String, Object> bankApi = (Map<String, Object>) circuitBreakers.get("bankApi");
        assertThat(bankApi.get("state")).isEqualTo("OPEN");

        assertNoFullAccountInLogs(output);
    }

    @Test
    void scenario8_invalidInputReturnsHardFieldErrors(CapturedOutput output) {
        HttpHeaders headers = standardHeaders("idem-invalid-tenure");
        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(25000), 3);

        ResponseEntity<ErrorResponse> response = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), ErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().rejectType()).isEqualTo(RejectType.HARD);
        assertThat(response.getBody().errors())
                .extracting(ErrorDetail::field)
                .containsExactly("tenureMonths");
        assertThat(fakeBankStore.getStatusCalls()).isZero();
        assertThat(fakeBankStore.getCreateCalls()).isZero();
        assertNoFullAccountInLogs(output);
    }

    @Test
    void scenario9_missingIdempotencyKeyReturns400(CapturedOutput output) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Client-Id", "novio");
        CreateDepositRequest request = new CreateDepositRequest("CUST-1001", SOURCE_ACCOUNT, BigDecimal.valueOf(25000), 12);

        ResponseEntity<ErrorResponse> response = restTemplate.postForEntity(
                "/v1/deposits", new HttpEntity<>(request, headers), ErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().rejectType()).isEqualTo(RejectType.HARD);
        assertThat(response.getBody().errors())
                .extracting(ErrorDetail::field)
                .containsExactly("Idempotency-Key");
        assertNoFullAccountInLogs(output);
    }

    @Test
    void scenario10_unknownTransactionRefReturns404(CapturedOutput output) {
        ResponseEntity<ErrorResponse> response = restTemplate.exchange(
                "/v1/deposits/FD000000000000000000",
                HttpMethod.GET,
                HttpEntity.EMPTY,
                ErrorResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().reasonCode()).isEqualTo("NOT_FOUND");
        assertThat(response.getBody().rejectType()).isEqualTo(RejectType.HARD);
        assertThat(response.getBody().transactionRef()).isEqualTo("FD000000000000000000");
        assertNoFullAccountInLogs(output);
    }

    private HttpHeaders standardHeaders(String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Idempotency-Key", idempotencyKey);
        headers.set("X-Client-Id", "novio");
        return headers;
    }

    private void assertNoFullAccountInLogs(CapturedOutput output) {
        assertThat(output.getAll()).doesNotContain(SOURCE_ACCOUNT);
    }
}
