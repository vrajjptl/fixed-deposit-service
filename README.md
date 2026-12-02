# Fixed Deposit Service

Stateless Spring Boot service that creates fixed deposits (FDs) through an external bank API with idempotent request handling, read timeouts, circuit breaking, and masked logging.

## Architecture

- `controller` (`DepositController`, `GlobalExceptionHandler`, `DepositLoggingFilter`): HTTP endpoints under `/v1/deposits`, unified error responses (`SOFT` / `HARD`), and one-line-per-request logging without full account numbers or bodies.
- `service` (`DepositService`, `DepositRequestValidator`, `TransactionRefGenerator`, `AccountMasker`): Input validation, deterministic 20-character `transactionRef` generation (`"FD"` + first 18 hex chars of `UUID.nameUUIDFromBytes(X-Client-Id + ":" + Idempotency-Key)`), status-before-create flow, and last-4 account masking.
- `connector` (`BankConnector`): Wraps bank calls with a Resilience4j circuit breaker (opens for 30s after 5 consecutive `503` or timeout failures) and a single retry on connection failures for status reads only. Create calls are never retried.
- `client` (`BankHttpClient`, `RestClientConfig`): Spring `RestClient` configured with a 2-second read timeout and base URL from `application.yml`.
- `fakebank`: Self-contained in-memory bank simulator under `/fake-bank`, called strictly over HTTP.

## Prerequisites

- Java 17+
- Maven 3.9+

## Running the Service

```bash
mvn spring-boot:run
```

The service starts on `http://localhost:8080` and calls the embedded fake bank at `http://localhost:8080/fake-bank`.

## Running Tests

```bash
mvn test
```

The JUnit 5 suite covers all 11 required scenarios, log masking verification, Resilience4j retry behavior on status reads vs. no-retry on create, and Actuator circuit breaker reporting.

## Sample Requests

### Scenario 1: Create FD (Success - 200)

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: req-1001" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 25000,
    "tenureMonths": 12
  }'
```

### Scenario 4: Slow Bank (Timeout -> 202 PENDING)

Amount `999` causes the fake bank to record the FD as `SUCCESS` first and delay 5 seconds before answering. With the 2-second read timeout, the service returns `202 Accepted` with `status: PENDING` and the `transactionRef`.

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: req-slow-999" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 999,
    "tenureMonths": 12
  }'
```

### Scenario 5: Retry After Timeout (200 SUCCESS, No Duplicate FD)

Replaying the exact request from Scenario 4 with the same `Idempotency-Key` and `X-Client-Id` queries the bank status endpoint first, finds the recorded `SUCCESS`, and returns `200 OK` without calling create again.

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: req-slow-999" \
  -H "X-Client-Id: novio" \
  -d '{
    "customerRef": "CUST-1001",
    "sourceAccount": "501234567890",
    "amount": 999,
    "tenureMonths": 12
  }'
```

### Status Lookup and Circuit Breaker State

```bash
curl -i http://localhost:8080/v1/deposits/<transactionRef>
curl -s http://localhost:8080/actuator/circuitbreakers
```

## Assumptions

- `transactionRef` uses `UUID.nameUUIDFromBytes` (UUID v3) over `<X-Client-Id>:<Idempotency-Key>` formatted as `"FD"` + first 18 lowercase hex characters.
- Because the service is stateless and the bank status response does not echo `sourceAccount`, `GET /v1/deposits/{transactionRef}` returns `maskedSourceAccount: null`, while `POST /v1/deposits` masks the incoming `sourceAccount`.
- During `POST /v1/deposits`, a `404` from the pre-create status check is expected and releases the circuit breaker permit so that 5 consecutive create failures (`503` or timeout) open the circuit breaker accurately.
- Status read retries (`max-attempts: 2`) apply strictly to `BankConnectionException` (connection failures), never to `404`, `503`, timeouts, or `POST /fake-bank/fd`.

## Concurrent Requests with the Same Key

If two requests with the same `X-Client-Id` and `Idempotency-Key` arrive at the exact same time:

1. Both derive the same `transactionRef` and check `GET /fake-bank/transactions/{transactionRef}` concurrently, both seeing `404`.
2. Both call `POST /fake-bank/fd` with that `transactionRef`.
3. The bank enforces uniqueness via `ConcurrentHashMap.putIfAbsent`, processing the first call and rejecting the second with `409 DUPLICATE_TRANSACTION`.
4. `DepositService` catches the `409` conflict and calls `GET /fake-bank/transactions/{transactionRef}` to return the winning transaction's outcome (or `202 PENDING` if the bank cannot yet confirm it).
5. Even under a race, at most one FD is ever opened. Avoiding the redundant `POST` altogether would require single-flight coalescing or a distributed lock keyed by `transactionRef`, which trades away strict statelessness across instances.
