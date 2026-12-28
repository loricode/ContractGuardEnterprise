package com.contractguard.domain.analysis.rules;

import static com.contractguard.domain.analysis.Severity.BREAKING;
import static com.contractguard.domain.analysis.Severity.COMPATIBLE;
import static com.contractguard.domain.analysis.Severity.WARNING;

import com.contractguard.domain.analysis.CompatibilityRule;
import com.contractguard.domain.analysis.CompatibilityRule.Finding;
import com.contractguard.domain.analysis.Comparison.OfOperation;
import com.contractguard.domain.analysis.Comparison.OfParameter;
import com.contractguard.domain.analysis.Comparison.OfRequestBody;
import com.contractguard.domain.analysis.Comparison.OfResponse;
import com.contractguard.domain.analysis.Comparison.OfMediaType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Reglas sobre operaciones, parámetros, cuerpos y respuestas. */
final class OperationRules {

    private OperationRules() {
    }

    static List<CompatibilityRule<?>> all() {
        return List.of(
                CompatibilityRule.of("operation-presence", OfOperation.class, OperationRules::operationPresence),
                CompatibilityRule.of("operation-deprecation", OfOperation.class, OperationRules::deprecation),
                CompatibilityRule.of("operation-security", OfOperation.class, OperationRules::security),
                CompatibilityRule.of("parameter-presence", OfParameter.class, OperationRules::parameterPresence),
                CompatibilityRule.of("parameter-required", OfParameter.class, OperationRules::parameterRequired),
                CompatibilityRule.of("request-body", OfRequestBody.class, OperationRules::requestBody),
                CompatibilityRule.of("media-type", OfMediaType.class, OperationRules::mediaType),
                CompatibilityRule.of("success-response", OfResponse.class, OperationRules::successResponse),
                CompatibilityRule.of("error-response", OfResponse.class, OperationRules::errorResponse));
    }

    private static Optional<Finding> operationPresence(OfOperation pair) {
        var name = pair.element().operation().method() + " " + pair.element().path();
        if (pair.head() == null) {
            return found(BREAKING, name, null, "La operación ya no existe");
        }
        return pair.base() == null ? found(COMPATIBLE, null, name, "Operación nueva") : Optional.empty();
    }

    private static Optional<Finding> deprecation(OfOperation pair) {
        if (pair.base() == null || pair.head() == null || pair.base().deprecated() == pair.head().deprecated()) {
            return Optional.empty();
        }
        return pair.head().deprecated()
                ? found(WARNING, "vigente", "obsoleta", "La operación se marcó como obsoleta y podría eliminarse")
                : found(COMPATIBLE, "obsoleta", "vigente", "La operación dejó de estar obsoleta");
    }

    private static Optional<Finding> security(OfOperation pair) {
        if (pair.base() == null || pair.head() == null || pair.base().security().equals(pair.head().security())) {
            return Optional.empty();
        }
        var before = alternatives(pair.base().security());
        var after = alternatives(pair.head().security());
        // Cada forma de acceso anterior debe seguir siendo suficiente.
        var stillAccepted = before.stream().allMatch(old -> after.stream().anyMatch(old::containsAll));
        return stillAccepted
                ? found(COMPATIBLE, describe(before), describe(after), "La autenticación anterior sigue siendo válida")
                : found(BREAKING, describe(before), describe(after), "La autenticación anterior ya no es suficiente");
    }

    private static Set<Set<String>> alternatives(Set<Set<String>> security) {
        return security.isEmpty() ? Set.of(Set.of()) : security;
    }

    private static String describe(Set<Set<String>> alternatives) {
        return alternatives.stream()
                .map(needed -> needed.isEmpty() ? "anónimo" : needed.stream().sorted().collect(Collectors.joining(" + ")))
                .sorted()
                .collect(Collectors.joining(" o "));
    }

    private static Optional<Finding> parameterPresence(OfParameter pair) {
        if (pair.base() == null) {
            return pair.head().required()
                    ? found(BREAKING, null, "obligatorio", "Parámetro nuevo y obligatorio")
                    : found(COMPATIBLE, null, "opcional", "Parámetro nuevo y opcional");
        }
        return pair.head() == null
                ? found(WARNING, pair.base().required() ? "obligatorio" : "opcional", null,
                        "El parámetro ya no existe; el proveedor podría ignorarlo o rechazarlo")
                : Optional.empty();
    }

    private static Optional<Finding> parameterRequired(OfParameter pair) {
        if (pair.base() == null || pair.head() == null || pair.base().required() == pair.head().required()) {
            return Optional.empty();
        }
        return pair.head().required()
                ? found(BREAKING, "opcional", "obligatorio", "El parámetro pasa a ser obligatorio")
                : found(COMPATIBLE, "obligatorio", "opcional", "El parámetro pasa a ser opcional");
    }

    private static Optional<Finding> requestBody(OfRequestBody pair) {
        var before = describe(pair.base());
        var after = describe(pair.head());
        if (before.equals(after)) {
            return Optional.empty();
        }
        if (after.equals("obligatorio")) {
            return found(BREAKING, before, after, "El cuerpo de la petición pasa a ser obligatorio");
        }
        return pair.head() == null
                ? found(WARNING, before, after, "La petición ya no admite cuerpo")
                : found(COMPATIBLE, before, after, "El cuerpo de la petición es opcional");
    }

    private static String describe(com.contractguard.domain.contract.RequestBody body) {
        if (body == null) {
            return "sin cuerpo";
        }
        return body.required() ? "obligatorio" : "opcional";
    }

    private static Optional<Finding> mediaType(OfMediaType pair) {
        if (pair.inBase() == pair.inHead()) {
            return Optional.empty();
        }
        return pair.inBase()
                ? found(BREAKING, pair.mediaType(), null, "El tipo de contenido ya no está disponible")
                : found(COMPATIBLE, null, pair.mediaType(), "Tipo de contenido nuevo");
    }

    private static Optional<Finding> successResponse(OfResponse pair) {
        if (!pair.success() || pair.inBase() == pair.inHead()) {
            return Optional.empty();
        }
        return pair.inBase()
                ? found(BREAKING, pair.status(), null, "El código de respuesta exitoso ya no existe")
                : found(COMPATIBLE, null, pair.status(), "Código de respuesta exitoso nuevo");
    }

    private static Optional<Finding> errorResponse(OfResponse pair) {
        if (pair.success()) {
            return Optional.empty();
        }
        if (!pair.inBase()) {
            return found(COMPATIBLE, null, pair.status(), "Respuesta de error nueva");
        }
        if (!pair.inHead()) {
            return found(WARNING, pair.status(), null, "La respuesta de error ya no está documentada");
        }
        return pair.contentChanged()
                ? found(WARNING, pair.status(), pair.status(), "Cambió el contenido de la respuesta de error")
                : Optional.empty();
    }

    private static Optional<Finding> found(
            com.contractguard.domain.analysis.Severity severity, String previous, String current, String text) {
        return Optional.of(new Finding(severity, previous, current, text));
    }
}
