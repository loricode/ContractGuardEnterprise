package com.contractguard.domain.registry;

import java.time.Instant;
import java.util.UUID;

public record ContractRevision(
        UUID id, UUID serviceId, int number, String declaredVersion, String content, String contentHash,
        String commitSha, Instant createdAt) {

    public Summary summary() {
        return new Summary(number, declaredVersion, contentHash, commitSha, createdAt);
    }

    /** Revisión sin el texto del contrato, para los listados. */
    public record Summary(
            int number, String declaredVersion, String contentHash, String commitSha, Instant createdAt) {
    }
}
