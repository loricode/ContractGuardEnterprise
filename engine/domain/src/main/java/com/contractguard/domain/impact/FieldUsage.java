package com.contractguard.domain.impact;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.RecursiveLocation;
import com.contractguard.domain.analysis.Scope;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.registry.Dependency;
import java.util.List;
import java.util.Optional;

/** Decide si un cambio afecta al uso que un consumidor declaró de una operación. */
final class FieldUsage {

    private final List<RecursiveLocation> recursiveLocations;

    FieldUsage(List<RecursiveLocation> recursiveLocations) {
        this.recursiveLocations = recursiveLocations;
    }

    Optional<AffectedService.Kind> impactOf(Change change, Dependency use) {
        if (!change.element().operation().equals(use.operation())) {
            return Optional.empty();
        }
        if (affectsEveryCaller(change)) {
            return Optional.of(AffectedService.Kind.CONFIRMED);
        }
        // Los parámetros no se declaran, así que no puede descartarse que el consumidor los use.
        if (change.element().scope() == Scope.PARAMETER || use.fields().isEmpty()) {
            return Optional.of(AffectedService.Kind.POTENTIAL);
        }
        return use.fields().stream().anyMatch(field -> isRelated(field, change))
                ? Optional.of(AffectedService.Kind.CONFIRMED)
                : Optional.empty();
    }

    private static boolean affectsEveryCaller(Change change) {
        var element = change.element();
        var wholePayload = element.location().equals("request") || element.location().equals("response");
        var newObligation = change.severity() == Severity.BREAKING && element.scope().isWrittenByClient()
                && (change.rule().endsWith("-presence") || change.rule().endsWith("-required"));
        return element.scope() == Scope.OPERATION || wholePayload || newObligation
                || element.location().startsWith("parameter.path.");
    }

    private boolean isRelated(String field, Change change) {
        var changed = change.element().location();
        if (overlaps(canonical(field, change), changed)) {
            return true;
        }
        // Quien usa la lista completa también usa lo que cambió dentro de sus elementos recursivos.
        return recursiveIn(change).anyMatch(found -> contains(found.equivalentTo().location(), changed)
                && overlaps(field, replacePrefix(
                        changed, found.equivalentTo().location(), found.repeated().location())));
    }

    /** Traduce {@code response.children[].children[].name} a {@code response.name}. */
    private String canonical(String field, Change change) {
        var current = field;
        var changed = true;
        while (changed) {
            var before = current;
            current = recursiveIn(change)
                    .filter(found -> contains(found.repeated().location(), before))
                    .findFirst()
                    .map(found -> replacePrefix(
                            before, found.repeated().location(), found.equivalentTo().location()))
                    .orElse(before);
            changed = !current.equals(before); // el equivalente siempre es más corto: termina
        }
        return current;
    }

    private java.util.stream.Stream<RecursiveLocation> recursiveIn(Change change) {
        return recursiveLocations.stream()
                .filter(found -> found.repeated().operation().equals(change.element().operation()));
    }

    private static String replacePrefix(String location, String prefix, String replacement) {
        return replacement + location.substring(prefix.length());
    }

    private static boolean overlaps(String a, String b) {
        return contains(a, b) || contains(b, a);
    }

    private static boolean contains(String parent, String location) {
        return location.equals(parent)
                || location.startsWith(parent) && ".[{".indexOf(location.charAt(parent.length())) >= 0;
    }
}
