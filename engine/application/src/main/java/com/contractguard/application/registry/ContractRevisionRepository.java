package com.contractguard.application.registry;

import com.contractguard.domain.registry.ContractRevision;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContractRevisionRepository {

    void add(ContractRevision revision);

    Optional<ContractRevision> findCurrent(UUID serviceId);

    Optional<ContractRevision> find(UUID serviceId, int number);

    /** @return {@code false} si esa fusión, u otra posterior, ya estaba registrada */
    boolean registerMerge(UUID serviceId, String commitSha, Instant mergedAt);

    /** De la más reciente a la más antigua. */
    List<ContractRevision.Summary> findSummaries(UUID serviceId);
}
