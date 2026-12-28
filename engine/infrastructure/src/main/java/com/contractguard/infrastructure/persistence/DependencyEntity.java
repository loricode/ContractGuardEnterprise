package com.contractguard.infrastructure.persistence;

import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.registry.Dependency;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "dependency")
class DependencyEntity {

    @Id
    UUID id;
    UUID consumerId;
    UUID providerId;
    @Enumerated(EnumType.STRING)
    HttpMethod httpMethod;
    String path;
    String normalizedPath;
    @JdbcTypeCode(SqlTypes.ARRAY)
    String[] fields;
    String testSuite;

    protected DependencyEntity() {
    }

    DependencyEntity(Dependency dependency) {
        this.id = UUID.randomUUID();
        this.consumerId = dependency.consumerId();
        this.providerId = dependency.providerId();
        this.httpMethod = dependency.operation().method();
        this.path = dependency.path();
        this.normalizedPath = dependency.operation().normalizedPath();
        this.fields = dependency.fields().toArray(String[]::new);
        this.testSuite = dependency.testSuite();
    }

    Dependency toDomain() {
        return new Dependency(consumerId, providerId, new OperationKey(httpMethod, normalizedPath), path,
                List.of(fields), testSuite);
    }
}
