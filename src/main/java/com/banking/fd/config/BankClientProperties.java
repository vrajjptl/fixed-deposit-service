package com.banking.fd.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "bank.client")
public record BankClientProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout
) {
}
