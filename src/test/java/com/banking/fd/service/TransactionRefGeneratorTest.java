package com.banking.fd.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TransactionRefGeneratorTest {

    private final TransactionRefGenerator generator = new TransactionRefGenerator();

    @Test
    void generatesDeterministicTwentyCharReference() {
        String first = generator.generate("novio", "key-123");
        String second = generator.generate("novio", "key-123");

        assertThat(first)
                .isEqualTo(second)
                .hasSize(20)
                .startsWith("FD")
                .matches("^FD[0-9a-f]{18}$");
    }

    @Test
    void differsAcrossClientsOrKeys() {
        String ref1 = generator.generate("novio", "key-123");
        String ref2 = generator.generate("other-client", "key-123");
        String ref3 = generator.generate("novio", "key-456");

        assertThat(ref1).isNotEqualTo(ref2);
        assertThat(ref1).isNotEqualTo(ref3);
        assertThat(ref2).isNotEqualTo(ref3);
    }
}
