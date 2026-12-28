package com.contractguard.infrastructure.persistence;

import com.contractguard.application.registry.DependencyRepository;
import com.contractguard.domain.registry.Dependency;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaDependencyRepository implements DependencyRepository {

    private static final String ORDER = " order by d.consumerId, d.providerId, d.normalizedPath, d.httpMethod";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void replace(UUID consumerId, UUID providerId, List<Dependency> dependencies) {
        entityManager.createQuery(
                        "delete from DependencyEntity d where d.consumerId = :consumer and d.providerId = :provider")
                .setParameter("consumer", consumerId).setParameter("provider", providerId).executeUpdate();
        dependencies.forEach(dependency -> entityManager.persist(new DependencyEntity(dependency)));
        entityManager.flush();
    }

    @Override
    public List<Dependency> findByConsumer(UUID consumerId) {
        return toDomain(query("where d.consumerId = :id").setParameter("id", consumerId));
    }

    @Override
    public List<Dependency> findByProvider(UUID providerId) {
        return toDomain(query("where d.providerId = :id").setParameter("id", providerId));
    }

    @Override
    public List<Dependency> findBetweenProjects(UUID first, UUID second) {
        return toDomain(query("""
                join ServiceEntity c on c.id = d.consumerId
                join ServiceEntity p on p.id = d.providerId
                where c.projectId = :first and p.projectId = :second
                   or c.projectId = :second and p.projectId = :first
                """).setParameter("first", first).setParameter("second", second));
    }

    @Override
    public List<Dependency> findAll() {
        return toDomain(query(""));
    }

    private TypedQuery<DependencyEntity> query(String clauses) {
        return entityManager.createQuery(
                "select d from DependencyEntity d " + clauses + ORDER, DependencyEntity.class);
    }

    private static List<Dependency> toDomain(TypedQuery<DependencyEntity> query) {
        return query.getResultStream().map(DependencyEntity::toDomain).toList();
    }
}
