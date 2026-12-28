package com.contractguard.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.contractguard")
public class ContractGuardApplication {

    public static void main(String[] args) {
        SpringApplication.run(ContractGuardApplication.class, args);
    }
}
