package com.contractguard.domain.impact;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.impact.AffectedService.Kind;
import com.contractguard.domain.registry.Dependency;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/** Determina qué servicios alcanzan los cambios de un proveedor. */
public final class ImpactAnalyzer {

    private static final class DirectImpact {
        private Kind kind = Kind.POTENTIAL;
        private final TreeSet<Change> changes = new TreeSet<>();

        private void add(Change change, Kind found) {
            changes.add(change);
            if (found == Kind.CONFIRMED) {
                kind = Kind.CONFIRMED;
            }
        }

        private boolean hasBreaking() {
            return changes.stream().anyMatch(change -> change.severity() == Severity.BREAKING);
        }
    }

    public Impact analyze(UUID providerId, ContractComparison comparison, DependencyGraph graph) {
        var usage = new FieldUsage(comparison.recursiveLocations());
        var relevant = comparison.changes().stream()
                .filter(change -> change.severity() != Severity.COMPATIBLE).toList();

        var direct = new LinkedHashMap<UUID, DirectImpact>();
        var tests = new ArrayList<RecommendedTest>();
        for (var use : graph.usesOf(providerId)) {
            var affected = false;
            for (var change : relevant) {
                var kind = usage.impactOf(change, use);
                if (kind.isPresent()) {
                    direct.computeIfAbsent(use.consumerId(), id -> new DirectImpact()).add(change, kind.get());
                    affected = true;
                }
            }
            if (affected) {
                tests.add(new RecommendedTest(graph.service(use.consumerId()).name(),
                        use.operation().method(), use.path(), use.testSuite()));
            }
        }
        return new Impact(affectedServices(providerId, direct, graph), tests);
    }

    /** Los cambios incompatibles se propagan aparte: una advertencia no debe acabar bloqueando a un tercero. */
    private static List<AffectedService> affectedServices(
            UUID providerId, Map<UUID, DirectImpact> direct, DependencyGraph graph) {
        var breaking = reach(providerId, direct.entrySet().stream()
                .filter(entry -> entry.getValue().hasBreaking()).map(Map.Entry::getKey).toList(), graph);
        var any = reach(providerId, direct.keySet(), graph);

        var result = new ArrayList<AffectedService>();
        any.forEach((id, path) -> {
            var own = direct.get(id);
            var severity = breaking.containsKey(id) ? Severity.BREAKING : Severity.WARNING;
            result.add(new AffectedService(graph.service(id), own == null ? Kind.TRANSITIVE : own.kind, severity,
                    breaking.getOrDefault(id, path), own == null ? List.of() : List.copyOf(own.changes)));
        });
        result.sort(Comparator.comparing(AffectedService::isDirect).reversed()
                .thenComparing(affected -> affected.service().name()));
        return result;
    }

    /** Recorrido en anchura desde los afectados directos: devuelve el camino más corto a cada servicio. */
    private static Map<UUID, List<String>> reach(
            UUID providerId, Collection<UUID> directConsumers, DependencyGraph graph) {
        var paths = new HashMap<UUID, List<String>>();
        var pending = new ArrayDeque<UUID>();
        var origin = List.of(graph.service(providerId).name());
        for (var id : directConsumers) {
            paths.put(id, append(origin, graph.service(id).name()));
            pending.add(id);
        }
        while (!pending.isEmpty()) {
            var current = pending.remove();
            for (Dependency use : graph.usesOf(current)) {
                var next = use.consumerId();
                if (!next.equals(providerId) && !paths.containsKey(next)) {
                    paths.put(next, append(paths.get(current), graph.service(next).name()));
                    pending.add(next);
                }
            }
        }
        return paths;
    }

    private static List<String> append(List<String> path, String name) {
        var longer = new ArrayList<>(path);
        longer.add(name);
        return List.copyOf(longer);
    }
}
