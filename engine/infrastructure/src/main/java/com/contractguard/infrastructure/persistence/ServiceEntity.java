package com.contractguard.infrastructure.persistence;

import com.contractguard.domain.registry.Criticality;
import com.contractguard.domain.registry.RegisteredService;
import com.contractguard.domain.registry.ServiceStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "service")
class ServiceEntity {

    @Id
    UUID id;
    UUID projectId;
    String name;
    String ownerTeam;
    @Enumerated(EnumType.STRING)
    Criticality criticality;
    @Enumerated(EnumType.STRING)
    ServiceStatus status;
    String repository;
    String contractPath;
    Instant updatedAt;

    protected ServiceEntity() {
    }

    ServiceEntity(RegisteredService service) {
        this.id = service.id();
        this.projectId = service.projectId();
        this.name = service.name();
        update(service);
    }

    final void update(RegisteredService service) {
        this.ownerTeam = service.ownerTeam();
        this.criticality = service.criticality();
        this.status = service.status();
        this.repository = service.repository();
        this.contractPath = service.contractPath();
        this.updatedAt = Instant.now();
    }

    RegisteredService toDomain() {
        return new RegisteredService(
                id, projectId, name, ownerTeam, criticality, status, repository, contractPath);
    }
}
