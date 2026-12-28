package com.contractguard.application.registry;

import com.contractguard.application.InvalidRequestException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.domain.registry.Criticality;
import com.contractguard.domain.registry.RegisteredService;
import com.contractguard.domain.registry.ServiceStatus;
import java.util.List;
import java.util.UUID;

public class ServiceRegistry {

    /** Datos que pueden cambiar. {@code status} nulo significa en funcionamiento. */
    public record Details(String ownerTeam, Criticality criticality, ServiceStatus status,
                          String repository, String contractPath) {
    }

    private final ServiceRepository services;
    private final ProjectRepository projects;
    private final UnitOfWork unitOfWork;

    public ServiceRegistry(ServiceRepository services, ProjectRepository projects, UnitOfWork unitOfWork) {
        this.services = services;
        this.projects = projects;
        this.unitOfWork = unitOfWork;
    }

    public RegisteredService register(UUID projectId, String name, Details details) {
        return unitOfWork.execute(() -> {
            if (projects.find(projectId).isEmpty()) {
                throw new NotFoundException("No existe el proyecto " + projectId);
            }
            var service = build(UUID.randomUUID(), projectId, name.strip(), details);
            services.add(service);
            return service;
        });
    }

    public RegisteredService update(UUID id, Details details) {
        return unitOfWork.execute(() -> {
            var current = require(id);
            var updated = build(id, current.projectId(), current.name(), details);
            services.update(updated);
            return updated;
        });
    }

    public RegisteredService get(UUID id) {
        return unitOfWork.execute(() -> require(id));
    }

    public List<RegisteredService> list(UUID projectId) {
        return unitOfWork.execute(() -> services.findAll(projectId));
    }

    private static RegisteredService build(UUID id, UUID projectId, String name, Details details) {
        if ((details.repository() == null) != (details.contractPath() == null)) {
            throw new InvalidRequestException("El repositorio y la ruta del contrato deben indicarse juntos");
        }
        return new RegisteredService(id, projectId, name, details.ownerTeam().strip(), details.criticality(),
                details.status() == null ? ServiceStatus.ACTIVE : details.status(),
                details.repository(), details.contractPath());
    }

    private RegisteredService require(UUID id) {
        return services.find(id).orElseThrow(() -> new NotFoundException("No existe el servicio " + id));
    }
}
