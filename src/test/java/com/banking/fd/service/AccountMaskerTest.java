package com.banking.fd.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountMaskerTest {

    private final AccountMasker masker = new AccountMasker();

    @Test
    void masksAllDigitsExceptLastFour() {
        assertThat(masker.mask("501234567890")).isEqualTo("XXXXXXXX7890");
        assertThat(masker.mask("123456789")).isEqualTo("XXXXX6789");
    }

    @Test
    void handlesShortAndNullInputs() {
        assertThat(masker.mask("1234")).isEqualTo("XXXX");
        assertThat(masker.mask(null)).isNull();
    }
}
