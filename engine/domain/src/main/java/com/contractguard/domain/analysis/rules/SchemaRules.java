package com.contractguard.domain.analysis.rules;

import static com.contractguard.domain.analysis.Severity.BREAKING;
import static com.contractguard.domain.analysis.Severity.COMPATIBLE;
import static com.contractguard.domain.analysis.Severity.WARNING;

import com.contractguard.domain.analysis.CompatibilityRule;
import com.contractguard.domain.analysis.CompatibilityRule.Finding;
import com.contractguard.domain.analysis.Comparison.OfProperty;
import com.contractguard.domain.analysis.Comparison.OfSchema;
import com.contractguard.domain.analysis.Severity;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reglas sobre campos y tipos. La petición admite ampliaciones (el proveedor acepta más) y la respuesta
 * admite reducciones (el proveedor envía un subconjunto de lo que el cliente ya sabía leer).
 */
final class SchemaRules {

    private SchemaRules() {
    }

    static List<CompatibilityRule<?>> all() {
        return List.of(
                CompatibilityRule.of("field-presence", OfProperty.class, SchemaRules::fieldPresence),
                CompatibilityRule.of("field-required", OfProperty.class, SchemaRules::fieldRequired),
                CompatibilityRule.of("type", OfSchema.class, SchemaRules::type),
                CompatibilityRule.of("format", OfSchema.class, SchemaRules::format),
                CompatibilityRule.of("nullability", OfSchema.class, SchemaRules::nullability),
                CompatibilityRule.of("enum-removed", OfSchema.class, SchemaRules::enumRemoved),
                CompatibilityRule.of("enum-added", OfSchema.class, SchemaRules::enumAdded),
                CompatibilityRule.of("alternatives", OfSchema.class, SchemaRules::alternatives),
                CompatibilityRule.of("constraints", OfSchema.class, SchemaRules::constraints));
    }

    private static Optional<Finding> fieldPresence(OfProperty pair) {
        var request = pair.element().scope().isWrittenByClient();
        if (pair.head() == null) {
            return request
                    ? found(WARNING, pair.base().type(), null,
                            "El campo ya no existe; el proveedor podría ignorarlo o rechazarlo")
                    : found(BREAKING, pair.base().type(), null, "La respuesta ya no incluye el campo");
        }
        if (pair.base() == null) {
            return request && pair.head().required()
                    ? found(BREAKING, null, pair.head().type(), "Campo nuevo y obligatorio en la petición")
                    : found(COMPATIBLE, null, pair.head().type(), "Campo nuevo");
        }
        return Optional.empty();
    }

    private static Optional<Finding> fieldRequired(OfProperty pair) {
        if (pair.base() == null || pair.head() == null || pair.base().required() == pair.head().required()) {
            return Optional.empty();
        }
        var nowRequired = pair.head().required();
        var before = nowRequired ? "opcional" : "obligatorio";
        var after = nowRequired ? "obligatorio" : "opcional";
        if (pair.element().scope().isWrittenByClient()) {
            return nowRequired
                    ? found(BREAKING, before, after, "El campo pasa a ser obligatorio en la petición")
                    : found(COMPATIBLE, before, after, "El campo pasa a ser opcional en la petición");
        }
        return nowRequired
                ? found(COMPATIBLE, before, after, "La respuesta garantiza el campo")
                : found(BREAKING, before, after, "La respuesta deja de garantizar el campo");
    }

    private static Optional<Finding> type(OfSchema pair) {
        var before = pair.base().types();
        var after = pair.head().types();
        if (before.equals(after) || pair.hasUnknownType()) {
            return Optional.empty();
        }
        var compatible = isWrittenByClient(pair) ? acceptsTypes(after, before) : acceptsTypes(before, after);
        return found(compatible ? COMPATIBLE : BREAKING, describeTypes(before), describeTypes(after),
                compatible ? "El tipo cambió de forma compatible" : "El tipo cambió de forma incompatible");
    }

    private static boolean acceptsTypes(Set<String> wide, Set<String> narrow) {
        if (wide.isEmpty()) {
            return true;
        }
        return !narrow.isEmpty() && narrow.stream().allMatch(
                type -> wide.contains(type) || type.equals("integer") && wide.contains("number"));
    }

    private static String describeTypes(Set<String> types) {
        return types.isEmpty() ? "cualquiera" : String.join(" | ", types);
    }

    private static Optional<Finding> format(OfSchema pair) {
        var before = pair.base().format();
        var after = pair.head().format();
        if (java.util.Objects.equals(before, after) || !pair.base().types().equals(pair.head().types())) {
            return Optional.empty();
        }
        var compatible = isWrittenByClient(pair) ? acceptsFormat(after, before) : acceptsFormat(before, after);
        return found(compatible ? COMPATIBLE : BREAKING, before, after,
                compatible ? "El formato cambió de forma compatible" : "El formato cambió de forma incompatible");
    }

    private static boolean acceptsFormat(String wide, String narrow) {
        return wide == null || wide.equals(narrow)
                || wide.equals("int64") && "int32".equals(narrow)
                || wide.equals("double") && "float".equals(narrow);
    }

    private static Optional<Finding> nullability(OfSchema pair) {
        if (pair.base().nullable() == pair.head().nullable() || pair.hasUnknownType()) {
            return Optional.empty();
        }
        var nowNullable = pair.head().nullable();
        var severity = nowNullable == isWrittenByClient(pair) ? COMPATIBLE : BREAKING;
        return found(severity, nowNullable ? "no admite nulos" : "admite nulos",
                nowNullable ? "admite nulos" : "no admite nulos",
                nowNullable ? "El valor pasa a admitir nulos" : "El valor deja de admitir nulos");
    }

    private static Optional<Finding> enumRemoved(OfSchema pair) {
        var before = pair.base().enumValues();
        var after = pair.head().enumValues();
        if (after.isEmpty() || before.isEmpty() && !sharesType(pair)) {
            return Optional.empty();
        }
        var severity = isWrittenByClient(pair) ? BREAKING : COMPATIBLE;
        if (before.isEmpty()) {
            return found(severity, "cualquier valor", String.join(", ", after),
                    "Los valores quedan limitados a una lista");
        }
        var removed = minus(before, after);
        return removed.isEmpty() ? Optional.empty()
                : found(severity, String.join(", ", removed), null, "Valores eliminados de la enumeración");
    }

    private static Optional<Finding> enumAdded(OfSchema pair) {
        var before = pair.base().enumValues();
        var after = pair.head().enumValues();
        if (before.isEmpty() || after.isEmpty() && !sharesType(pair)) {
            return Optional.empty();
        }
        var severity = isWrittenByClient(pair) ? COMPATIBLE : WARNING;
        if (after.isEmpty()) {
            return found(severity, String.join(", ", before), "cualquier valor",
                    "Los valores dejan de estar limitados a una lista");
        }
        var added = minus(after, before);
        return added.isEmpty() ? Optional.empty()
                : found(severity, null, String.join(", ", added), "Valores añadidos a la enumeración");
    }

    private static Set<String> minus(Set<String> all, Set<String> excluded) {
        var rest = new TreeSet<>(all);
        rest.removeAll(excluded);
        return rest;
    }

    private static Optional<Finding> alternatives(OfSchema pair) {
        return pair.alternativesChanged()
                ? found(WARNING, null, null,
                        "Cambió una composición oneOf, anyOf o not; requiere revisión manual")
                : Optional.empty();
    }

    private static Optional<Finding> constraints(OfSchema pair) {
        var before = pair.base().constraints();
        var after = pair.head().constraints();
        if (before.equals(after) || !sharesType(pair)) {
            return Optional.empty();
        }
        var names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        names.removeIf(name -> java.util.Objects.equals(before.get(name), after.get(name)));
        return found(WARNING, describeConstraints(names, before), describeConstraints(names, after),
                "Cambiaron restricciones del valor; requiere revisión manual");
    }

    private static String describeConstraints(Set<String> names, java.util.Map<String, String> values) {
        return names.stream()
                .map(name -> name + ": " + values.getOrDefault(name, "sin definir"))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    /** Evita repetir el cambio de tipo como cambio de enumeración o de restricciones. */
    private static boolean sharesType(OfSchema pair) {
        return pair.base().types().equals(pair.head().types());
    }

    private static boolean isWrittenByClient(OfSchema pair) {
        return pair.element().scope().isWrittenByClient();
    }

    private static Optional<Finding> found(Severity severity, String previous, String current, String text) {
        return Optional.of(new Finding(severity, previous, current, text));
    }
}
