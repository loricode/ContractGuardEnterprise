package com.contractguard.application.github;

import com.contractguard.application.evaluation.EvaluationReport;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisRepository {

    enum Status {
        PENDING, COMPLETED, INVALID_CONTRACT, FAILED;

        /** Un fallo puede repetirse; una decisión sobre los mismos commits no cambia. */
        boolean isFinal() {
            return this == COMPLETED || this == INVALID_CONTRACT;
        }
    }

    record Reference(UUID id, Status status) {
    }

    record Analysis(UUID id, UUID serviceId, String service, int pullRequest, String baseSha, String headSha,
                    Status status, EvaluationReport report, String error, Instant createdAt, Instant completedAt) {
    }

    /** Devuelve el análisis de esos commits y lo crea si no existe. */
    Reference findOrCreate(UUID serviceId, int pullRequest, String baseSha, String headSha);

    /** @return {@code false} si ya tenía un resultado definitivo, que no se modifica */
    boolean complete(UUID id, EvaluationReport report);

    /** @return {@code false} si ya tenía un resultado definitivo, que no se modifica */
    boolean fail(UUID id, Status status, String error);

    Optional<Analysis> find(UUID id);
}
