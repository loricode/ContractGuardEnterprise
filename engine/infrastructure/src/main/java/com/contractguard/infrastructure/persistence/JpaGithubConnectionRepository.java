package com.contractguard.infrastructure.persistence;

import com.contractguard.application.registry.GithubConnectionRepository;
import com.contractguard.domain.registry.GithubConnection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaGithubConnectionRepository implements GithubConnectionRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void add(GithubConnection connection) {
        entityManager.persist(new GithubConnectionEntity(connection));
        Constraints.flush(entityManager);
    }

    @Override
    public Optional<GithubConnection> find(UUID id) {
        return Optional.ofNullable(entityManager.find(GithubConnectionEntity.class, id))
                .map(GithubConnectionEntity::toDomain);
    }

    @Override
    public List<GithubConnection> findAll() {
        return entityManager.createQuery(
                        "select c from GithubConnectionEntity c order by lower(c.name)", GithubConnectionEntity.class)
                .getResultStream().map(GithubConnectionEntity::toDomain).toList();
    }

    @Override
    public void lock(UUID id) {
        entityManager.createNativeQuery("select id from contractguard.github_connection where id = :id for update")
                .setParameter("id", id).getResultList();
    }
}
