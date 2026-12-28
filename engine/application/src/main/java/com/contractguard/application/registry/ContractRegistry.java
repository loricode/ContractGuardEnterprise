package com.contractguard.application.registry;

import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.ContractFingerprinter;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.domain.registry.ContractRevision;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ContractRegistry {

    /** @param created {@code false} si el contenido ya era el de la revisión vigente */
    public record Publication(ContractRevision revision, boolean created) {
    }

    private final ContractRevisionRepository revisions;
    private final ServiceRepository services;
    private final ContractReader reader;
    private final ContractFingerprinter fingerprinter;
    private final UnitOfWork unitOfWork;

    public ContractRegistry(ContractRevisionRepository revisions, ServiceRepository services,
                            ContractReader reader, ContractFingerprinter fingerprinter, UnitOfWork unitOfWork) {
        this.revisions = revisions;
        this.services = services;
        this.reader = reader;
        this.fingerprinter = fingerprinter;
        this.unitOfWork = unitOfWork;
    }

    public Publication publish(UUID serviceId, String content, String commitSha) {
        // Fuera de la transacción: leer un contrato grande no debe retener una conexión ni un bloqueo.
        var version = reader.read(content).version();
        var hash = fingerprinter.fingerprint(content);
        return unitOfWork.execute(() -> {
            requireService(serviceId);
            services.lock(serviceId);
            return save(serviceId, content, version, hash, commitSha);
        });
    }

    /** Registra el contrato de una fusión, salvo que esa u otra posterior ya se hubiera registrado. */
    public void publishMerged(UUID serviceId, String content, String commitSha, Instant mergedAt) {
        var version = reader.read(content).version();
        var hash = fingerprinter.fingerprint(content);
        unitOfWork.execute(() -> {
            services.lock(serviceId);
            if (revisions.registerMerge(serviceId, commitSha, mergedAt)) {
                save(serviceId, content, version, hash, commitSha);
            }
            return null;
        });
    }

    private Publication save(UUID serviceId, String content, String version, String hash, String commitSha) {
        var current = revisions.findCurrent(serviceId);
        if (current.isPresent() && current.get().contentHash().equals(hash)) {
            return new Publication(current.get(), false);
        }
        var number = current.map(revision -> revision.number() + 1).orElse(1);
        var revision = new ContractRevision(
                UUID.randomUUID(), serviceId, number, version, content, hash, commitSha, Instant.now());
        revisions.add(revision);
        return new Publication(revision, true);
    }

    public List<ContractRevision.Summary> list(UUID serviceId) {
        return unitOfWork.execute(() -> {
            requireService(serviceId);
            return revisions.findSummaries(serviceId);
        });
    }

    public ContractRevision get(UUID serviceId, int number) {
        return unitOfWork.execute(() -> revisions.find(serviceId, number).orElseThrow(
                () -> new NotFoundException("El servicio no tiene la revisión " + number)));
    }

    private void requireService(UUID id) {
        if (services.find(id).isEmpty()) {
            throw new NotFoundException("No existe el servicio " + id);
        }
    }
}
