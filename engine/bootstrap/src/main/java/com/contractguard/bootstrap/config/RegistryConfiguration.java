package com.contractguard.bootstrap.config;

import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.CompareContracts;
import com.contractguard.application.contract.ContractFingerprinter;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.application.evaluation.EvaluateContractChange;
import com.contractguard.application.registry.ContractRegistry;
import com.contractguard.application.registry.ContractRevisionRepository;
import com.contractguard.application.registry.DependencyRegistry;
import com.contractguard.application.registry.DependencyRepository;
import com.contractguard.application.registry.ProjectRegistry;
import com.contractguard.application.registry.ProjectRepository;
import com.contractguard.application.registry.ServiceRegistry;
import com.contractguard.application.registry.ServiceRepository;
import com.contractguard.domain.risk.ChangeEvaluator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RegistryConfiguration {

    @Bean
    ProjectRegistry projectRegistry(ProjectRepository projects, ServiceRepository services,
                                    DependencyRepository dependencies, UnitOfWork unitOfWork) {
        return new ProjectRegistry(projects, services, dependencies, unitOfWork);
    }

    @Bean
    ServiceRegistry serviceRegistry(
            ServiceRepository services, ProjectRepository projects, UnitOfWork unitOfWork) {
        return new ServiceRegistry(services, projects, unitOfWork);
    }

    @Bean
    ContractRegistry contractRegistry(ContractRevisionRepository revisions, ServiceRepository services,
                                      ContractReader reader, ContractFingerprinter fingerprinter,
                                      UnitOfWork unitOfWork) {
        return new ContractRegistry(revisions, services, reader, fingerprinter, unitOfWork);
    }

    @Bean
    DependencyRegistry dependencyRegistry(DependencyRepository dependencies, ServiceRepository services,
                                          ProjectRepository projects, ContractRevisionRepository revisions,
                                          ContractReader reader, UnitOfWork unitOfWork) {
        return new DependencyRegistry(dependencies, services, projects, revisions, reader, unitOfWork);
    }

    @Bean
    EvaluateContractChange evaluateContractChange(
            ServiceRepository services, ContractRevisionRepository revisions, DependencyRepository dependencies,
            CompareContracts compareContracts, UnitOfWork unitOfWork) {
        return new EvaluateContractChange(
                services, revisions, dependencies, compareContracts, new ChangeEvaluator(), unitOfWork);
    }
}
