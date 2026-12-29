package com.contractguard.application.insight;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Compatibilidad de los análisis de un periodo.
 *
 * @param undecided               análisis en curso, con contrato no válido o no completados
 * @param compatibilityPercentage {@code null} si ningún análisis produjo una decisión
 */
public record CompatibilitySummary(
        Instant from, Instant to, int passed, int warning, int blocked, int undecided,
        Integer compatibilityPercentage, List<Week> weeks, List<RiskyService> riskiestServices) {

    /** @param start lunes, en UTC */
    public record Week(LocalDate start, int analyses, int withBreaking, Integer compatibilityPercentage) {

        public Week(LocalDate start, int analyses, int withBreaking) {
            this(start, analyses, withBreaking, percentage(analyses, withBreaking));
        }
    }

    /** @param analysisId análisis con la mayor puntuación del periodo */
    public record RiskyService(
            UUID serviceId, String service, UUID analysisId, int riskScore, String riskLevel) {
    }

    /** Redondea hacia abajo: con un solo cambio incompatible nunca muestra 100. */
    public static Integer percentage(int analyses, int withBreaking) {
        return analyses == 0 ? null : (int) (100L * (analyses - withBreaking) / analyses);
    }
}
