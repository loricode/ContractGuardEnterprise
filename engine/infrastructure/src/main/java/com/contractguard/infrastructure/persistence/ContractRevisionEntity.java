package com.contractguard.infrastructure.persistence;

import com.contractguard.domain.registry.ContractRevision;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "contract_revision")
class ContractRevisionEntity {

    @Id
    UUID id;
    UUID serviceId;
    int revisionNumber;
    String declaredVersion;
    String content;
    String contentHash;
    String commitSha;
    Instant createdAt;

    protected ContractRevisionEntity() {
    }

    ContractRevisionEntity(ContractRevision revision) {
        this.id = revision.id();
        this.serviceId = revision.serviceId();
        this.revisionNumber = revision.number();
        this.declaredVersion = revision.declaredVersion();
        this.content = revision.content();
        this.contentHash = revision.contentHash();
        this.commitSha = revision.commitSha();
        this.createdAt = revision.createdAt();
    }

    ContractRevision toDomain() {
        return new ContractRevision(
                id, serviceId, revisionNumber, declaredVersion, content, contentHash, commitSha, createdAt);
    }
}
