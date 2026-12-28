package com.contractguard.application.registry;

import com.contractguard.domain.registry.Dependency;
import java.util.List;
import java.util.UUID;

public interface DependencyRepository {

    /** Sustituye todo lo que el consumidor declaró del proveedor. */
    void replace(UUID consumerId, UUID providerId, List<Dependency> dependencies);

    List<Dependency> findByConsumer(UUID consumerId);

    List<Dependency> findByProvider(UUID providerId);

    List<Dependency> findBetweenProjects(UUID first, UUID second);

    List<Dependency> findAll();
}
