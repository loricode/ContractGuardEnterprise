package com.contractguard.bootstrap.config;

import com.contractguard.application.contract.CompareContracts;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.domain.analysis.ContractComparator;
import com.contractguard.domain.analysis.rules.DefaultRules;
import com.contractguard.infrastructure.openapi.OpenApiContractReader;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class ContractAnalysisConfiguration {

    @Bean
    OpenApiContractReader contractReader() {
        return new OpenApiContractReader();
    }

    @Bean
    ContractComparator contractComparator() {
        return new ContractComparator(DefaultRules.all());
    }

    /** Acotado: limita la memoria usada al leer contratos y rechaza el exceso en lugar de acumularlo. */
    @Bean
    ThreadPoolTaskExecutor contractReadingExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("contract-reader-");
        return executor;
    }

    @Bean
    CompareContracts compareContracts(ContractReader reader, ContractComparator comparator,
                                      @Qualifier("contractReadingExecutor") ThreadPoolTaskExecutor executor) {
        return new CompareContracts(reader, comparator, executor);
    }
}
