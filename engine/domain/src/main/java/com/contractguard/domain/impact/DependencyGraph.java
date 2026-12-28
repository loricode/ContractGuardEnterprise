package com.contractguard.domain.impact;

import com.contractguard.domain.registry.Dependency;
import com.contractguard.domain.registry.ServiceStatus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Consumidores vigentes de cada servicio. Los retirados quedan fuera y no propagan impacto. */
public final class DependencyGraph {

    private final Map<UUID, ServiceNode> services;
    private final Map<UUID, List<Dependency>> byProvider = new HashMap<>();

    public DependencyGraph(Collection<ServiceNode> services, Collection<Dependency> dependencies) {
        this.services = services.stream().collect(Collectors.toMap(ServiceNode::id, service -> service));
        dependencies.stream()
                .filter(use -> service(use.consumerId()).status() != ServiceStatus.RETIRED)
                .sorted(Comparator.comparing((Dependency use) -> service(use.consumerId()).name())
                        .thenComparing(Dependency::operation))
                .forEach(use -> byProvider.computeIfAbsent(use.providerId(), id -> new ArrayList<>()).add(use));
    }

    ServiceNode service(UUID id) {
        var service = services.get(id);
        if (service == null) {
            throw new IllegalArgumentException("Servicio desconocido en el grafo: " + id);
        }
        return service;
    }

    List<Dependency> usesOf(UUID providerId) {
        return byProvider.getOrDefault(providerId, List.of());
    }
}
