package com.banking.fd.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TransactionRefGenerator {

    private static final String PREFIX = "FD";
    private static final int HEX_LENGTH = 18;

    public String generate(String clientId, String idempotencyKey) {
        String source = clientId + ":" + idempotencyKey;
        UUID uuid = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
        String hex = uuid.toString().replace("-", "");
        return PREFIX + hex.substring(0, HEX_LENGTH);
    }
}
