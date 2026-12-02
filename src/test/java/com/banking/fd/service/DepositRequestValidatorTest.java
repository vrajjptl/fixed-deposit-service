package com.banking.fd.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.banking.fd.config.DepositProperties;
import com.banking.fd.dto.CreateDepositRequest;
import com.banking.fd.dto.ErrorDetail;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DepositRequestValidatorTest {

    private final DepositRequestValidator validator = new DepositRequestValidator(new DepositProperties(10));

    @Test
    void rejectsDecimalAndSmallAmountsAndProducesOneErrorPerField() {
        CreateDepositRequest request = new CreateDepositRequest(
                "",
                "123",
                new BigDecimal("10.5"),
                3
        );

        DepositValidationException ex = catchThrowableOfType(
                DepositValidationException.class,
                () -> validator.validate(null, " ", request, null)
        );

        assertThat(ex).isNotNull();
        assertThat(ex.getErrors())
                .extracting(ErrorDetail::field)
                .containsExactlyInAnyOrder(
                        "Idempotency-Key",
                        "X-Client-Id",
                        "customerRef",
                        "sourceAccount",
                        "amount",
                        "tenureMonths"
                );
    }

    @Test
    void acceptsValidBoundaryValues() {
        CreateDepositRequest request = new CreateDepositRequest(
                "CUST-1",
                "123456789",
                new BigDecimal("10"),
                6
        );

        validator.validate("key-1", "novio", request, "FD123456789012345678");
    }
}
