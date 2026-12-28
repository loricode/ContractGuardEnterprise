package com.contractguard.application.registry;

import com.contractguard.application.ConflictException;
import com.contractguard.application.InvalidRequestException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.domain.registry.Project;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class ProjectRegistry {

    private final ProjectRepository projects;
    private final ServiceRepository services;
    private final DependencyRepository dependencies;
    private final UnitOfWork unitOfWork;

    public ProjectRegistry(ProjectRepository projects, ServiceRepository services,
                           DependencyRepository dependencies, UnitOfWork unitOfWork) {
        this.projects = projects;
        this.services = services;
        this.dependencies = dependencies;
        this.unitOfWork = unitOfWork;
    }

    public Project create(String name, String description) {
        return unitOfWork.execute(() -> {
            var project = new Project(UUID.randomUUID(), name.strip(), description, List.of(), null);
            projects.add(project);
            return project;
        });
    }

    public Project get(UUID id) {
        return unitOfWork.execute(() -> require(id));
    }

    public List<Project> list() {
        return unitOfWork.execute(projects::findAll);
    }

    public Project relate(UUID id, UUID otherId) {
        if (id.equals(otherId)) {
            throw new InvalidRequestException("Un proyecto no puede relacionarse consigo mismo");
        }
        return unitOfWork.execute(() -> {
            require(id);
            require(otherId);
            projects.lock(id, otherId);
            if (!require(id).canDependOn(otherId)) {
                projects.relate(id, otherId);
            }
            return require(id);
        });
    }

    public Project unrelate(UUID id, UUID otherId) {
        return unitOfWork.execute(() -> {
            require(id);
            require(otherId);
            // Mismo bloqueo que al declarar dependencias: no puede aparecer una entre la comprobación y el borrado.
            projects.lock(id, otherId);
            var inUse = dependencies.findBetweenProjects(id, otherId);
            if (!inUse.isEmpty()) {
                var names = services.findAll(null).stream()
                        .collect(Collectors.toMap(service -> service.id(), service -> service.name()));
                throw new ConflictException("La relación está en uso: " + inUse.stream()
                        .map(use -> names.get(use.consumerId()) + " → " + names.get(use.providerId())
                                + " " + use.operation().method() + " " + use.path())
                        .collect(Collectors.joining("; ")));
            }
            var connection = require(id).githubConnectionId();
            if (connection != null && connection.equals(require(otherId).githubConnectionId())) {
                throw new ConflictException("Los proyectos comparten una conexión de GitHub; antes hay que separarla");
            }
            projects.unrelate(id, otherId);
            return require(id);
        });
    }

    private Project require(UUID id) {
        return projects.find(id).orElseThrow(() -> new NotFoundException("No existe el proyecto " + id));
    }
}
