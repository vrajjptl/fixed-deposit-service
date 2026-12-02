package com.banking.fd.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "deposit")
public record DepositProperties(long minAmount) {
}
