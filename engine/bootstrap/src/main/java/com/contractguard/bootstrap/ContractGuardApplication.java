package com.contractguard.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

@SpringBootApplication(scanBasePackages = "com.contractguard")
@EntityScan("com.contractguard.infrastructure.persistence")
@ConfigurationPropertiesScan
public class ContractGuardApplication {

    public static void main(String[] args) {
        SpringApplication.run(ContractGuardApplication.class, args);
    }
}
