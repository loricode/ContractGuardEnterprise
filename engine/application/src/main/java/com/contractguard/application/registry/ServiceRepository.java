package com.contractguard.application.registry;

import com.contractguard.domain.impact.ServiceNode;
import com.contractguard.domain.registry.RegisteredService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceRepository {

    /** @throws com.contractguard.application.ConflictException si el nombre o el repositorio ya existen */
    void add(RegisteredService service);

    void update(RegisteredService service);

    Optional<RegisteredService> find(UUID id);

    /** Sin distinguir mayúsculas, como GitHub. */
    Optional<RegisteredService> findByRepository(String repository);

    /** @param projectId solo los de ese proyecto, o {@code null} para todos */
    List<RegisteredService> findAll(UUID projectId);

    /** Bloquea el servicio hasta el fin de la transacción. */
    void lock(UUID id);

    List<ServiceNode> findAllNodes();
}
