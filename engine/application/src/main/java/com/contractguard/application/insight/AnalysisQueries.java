package com.contractguard.application.insight;

import com.contractguard.domain.risk.GateResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Consultas de solo lectura para el dashboard. */
public interface AnalysisQueries {

    /** @param decision y los campos de riesgo son {@code null} si el análisis no produjo una decisión */
    record Summary(UUID id, UUID serviceId, String service, UUID projectId, int pullRequest, String headSha,
                   String status, GateResult.Decision decision, Integer riskScore, String riskLevel,
                   Instant createdAt) {
    }

    /**
     * @param projectIds vacío para todos los proyectos
     * @param serviceId  {@code null} para todos los servicios
     * @param decision   {@code null} para todas, también los análisis sin decisión
     * @param before     último análisis ya mostrado, o {@code null} para empezar por el más reciente
     */
    record Filter(List<UUID> projectIds, UUID serviceId, GateResult.Decision decision, UUID before, int limit) {
    }

    /** Del más reciente al más antiguo. */
    List<Summary> find(Filter filter);

    CompatibilitySummary summarize(List<UUID> projectIds, Instant from, Instant to);
}
