package com.contractguard.domain.analysis;

import java.util.Optional;
import java.util.function.Function;

/**
 * Regla independiente sobre un tipo de elemento. Añadir una no exige modificar las demás ni el recorrido.
 *
 * @param <T> tipo de comparación que evalúa
 */
public interface CompatibilityRule<T extends Comparison> {

    /** Identificador estable, visible en los informes. */
    String id();

    Class<T> target();

    Optional<Finding> evaluate(T comparison);

    record Finding(Severity severity, String previous, String current, String explanation) {
    }

    static <T extends Comparison> CompatibilityRule<T> of(
            String id, Class<T> target, Function<T, Optional<Finding>> evaluation) {
        return new CompatibilityRule<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Class<T> target() {
                return target;
            }

            @Override
            public Optional<Finding> evaluate(T comparison) {
                return evaluation.apply(comparison);
            }
        };
    }
}
