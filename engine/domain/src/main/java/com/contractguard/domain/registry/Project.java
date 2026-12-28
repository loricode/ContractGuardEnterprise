package com.contractguard.domain.registry;

import java.util.List;
import java.util.UUID;

/** @param relatedProjectIds proyectos relacionados directamente; la relación no se extiende a terceros */
public record Project(UUID id, String name, String description, List<UUID> relatedProjectIds) {

    public Project {
        relatedProjectIds = List.copyOf(relatedProjectIds);
    }

    public boolean canDependOn(UUID otherProjectId) {
        return id.equals(otherProjectId) || relatedProjectIds.contains(otherProjectId);
    }
}
