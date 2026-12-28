package com.contractguard.application.registry;

import com.contractguard.domain.registry.Project;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository {

    /** @throws com.contractguard.application.ConflictException si el nombre ya existe */
    void add(Project project);

    Optional<Project> find(UUID id);

    List<Project> findAll();

    /** Bloquea los proyectos hasta el fin de la transacción, siempre en el mismo orden. */
    void lock(UUID first, UUID second);

    void relate(UUID first, UUID second);

    void unrelate(UUID first, UUID second);

    List<Project> findByConnection(UUID connectionId);

    /** @param connectionId {@code null} para dejar el proyecto sin conexión */
    void assignConnection(UUID projectId, UUID connectionId);
}
