package com.contractguard.bootstrap.config;

import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.application.evaluation.EvaluateContractChange;
import com.contractguard.application.github.AnalysisEvents;
import com.contractguard.application.github.AnalysisRepository;
import com.contractguard.application.github.AnalyzePullRequest;
import com.contractguard.application.github.EventLog;
import com.contractguard.application.github.PublicationQueue;
import com.contractguard.application.github.PublishPendingResults;
import com.contractguard.application.github.PullRequestGateway;
import com.contractguard.application.registry.ContractRegistry;
import com.contractguard.application.registry.GithubConnectionRegistry;
import com.contractguard.application.registry.GithubConnectionRepository;
import com.contractguard.application.registry.ProjectRepository;
import com.contractguard.application.registry.ServiceRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class GithubConfiguration {

    @Bean
    GithubConnectionRegistry githubConnectionRegistry(
            GithubConnectionRepository connections, ProjectRepository projects, UnitOfWork unitOfWork) {
        return new GithubConnectionRegistry(connections, projects, unitOfWork);
    }

    @Bean
    PublishPendingResults publishPendingResults(PublicationQueue queue, GithubConnectionRepository connections,
                                                PullRequestGateway gateway, UnitOfWork unitOfWork) {
        return new PublishPendingResults(queue, connections, gateway, unitOfWork);
    }

    @Bean
    AnalyzePullRequest analyzePullRequest(
            GithubConnectionRepository connections, ProjectRepository projects, ServiceRepository services,
            AnalysisRepository analyses, PublicationQueue publications,
            EventLog eventLog, PullRequestGateway gateway, ContractReader reader, EvaluateContractChange evaluation,
            ContractRegistry contracts, AnalysisEvents events, UnitOfWork unitOfWork, ApiProperties properties) {
        return new AnalyzePullRequest(connections, projects, services, analyses, publications, eventLog,
                gateway, reader, evaluation, contracts, events, unitOfWork, properties.dashboardUrl());
    }
}
