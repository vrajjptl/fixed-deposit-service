package com.banking.fd;

import com.banking.fd.config.BankClientProperties;
import com.banking.fd.config.DepositProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({BankClientProperties.class, DepositProperties.class})
public class FixedDepositApplication {

    public static void main(String[] args) {
        SpringApplication.run(FixedDepositApplication.class, args);
    }
}
