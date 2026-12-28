package com.contractguard.domain.registry;

import java.util.UUID;

/** @param repository repositorio de GitHub como {@code propietario/nombre}, o {@code null} */
public record RegisteredService(
        UUID id,
        UUID projectId,
        String name,
        String ownerTeam,
        Criticality criticality,
        ServiceStatus status,
        String repository,
        String contractPath) {
}
