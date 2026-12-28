package com.contractguard.infrastructure.persistence;

import com.contractguard.application.registry.ContractRevisionRepository;
import com.contractguard.domain.registry.ContractRevision;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaContractRevisionRepository implements ContractRevisionRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void add(ContractRevision revision) {
        entityManager.persist(new ContractRevisionEntity(revision));
        entityManager.flush();
    }

    @Override
    public Optional<ContractRevision> findCurrent(UUID serviceId) {
        return entityManager.createQuery("""
                        select r from ContractRevisionEntity r
                        where r.serviceId = :serviceId order by r.revisionNumber desc
                        """, ContractRevisionEntity.class)
                .setParameter("serviceId", serviceId).setMaxResults(1)
                .getResultStream().findFirst().map(ContractRevisionEntity::toDomain);
    }

    @Override
    public Optional<ContractRevision> find(UUID serviceId, int number) {
        return entityManager.createQuery("""
                        select r from ContractRevisionEntity r
                        where r.serviceId = :serviceId and r.revisionNumber = :number
                        """, ContractRevisionEntity.class)
                .setParameter("serviceId", serviceId).setParameter("number", number)
                .getResultStream().findFirst().map(ContractRevisionEntity::toDomain);
    }

    @Override
    public List<ContractRevision.Summary> findSummaries(UUID serviceId) {
        return entityManager.createQuery("""
                        select new com.contractguard.domain.registry.ContractRevision$Summary(
                            r.revisionNumber, r.declaredVersion, r.contentHash, r.commitSha, r.createdAt)
                        from ContractRevisionEntity r
                        where r.serviceId = :serviceId order by r.revisionNumber desc
                        """, ContractRevision.Summary.class)
                .setParameter("serviceId", serviceId).getResultList();
    }
}
