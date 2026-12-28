package com.contractguard.infrastructure.persistence;

import com.contractguard.application.registry.ServiceRepository;
import com.contractguard.domain.impact.ServiceNode;
import com.contractguard.domain.registry.RegisteredService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaServiceRepository implements ServiceRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void add(RegisteredService service) {
        entityManager.persist(new ServiceEntity(service));
        Constraints.flush(entityManager);
    }

    @Override
    public void update(RegisteredService service) {
        entityManager.find(ServiceEntity.class, service.id()).update(service);
        Constraints.flush(entityManager);
    }

    @Override
    public Optional<RegisteredService> find(UUID id) {
        return Optional.ofNullable(entityManager.find(ServiceEntity.class, id)).map(ServiceEntity::toDomain);
    }

    @Override
    public Optional<RegisteredService> findByRepository(String repository) {
        return entityManager.createQuery(
                        "select s from ServiceEntity s where lower(s.repository) = lower(:repository)",
                        ServiceEntity.class)
                .setParameter("repository", repository).getResultStream().findFirst().map(ServiceEntity::toDomain);
    }

    @Override
    public List<RegisteredService> findAll(UUID projectId) {
        var filter = projectId == null ? "" : "where s.projectId = :projectId ";
        var query = entityManager.createQuery(
                "select s from ServiceEntity s " + filter + "order by lower(s.name)", ServiceEntity.class);
        if (projectId != null) {
            query.setParameter("projectId", projectId);
        }
        return query.getResultStream().map(ServiceEntity::toDomain).toList();
    }

    @Override
    public void lock(UUID id) {
        entityManager.createNativeQuery("select id from contractguard.service where id = :id for update")
                .setParameter("id", id).getResultList();
    }

    @Override
    public List<ServiceNode> findAllNodes() {
        return entityManager.createQuery("""
                select new com.contractguard.domain.impact.ServiceNode(
                    s.id, s.name, p.name, s.criticality, s.status)
                from ServiceEntity s join ProjectEntity p on p.id = s.projectId
                """, ServiceNode.class).getResultList();
    }
}
