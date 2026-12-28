package com.contractguard.infrastructure.persistence;

import com.contractguard.application.registry.ProjectRepository;
import com.contractguard.domain.registry.Project;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Repository;

@Repository
class JpaProjectRepository implements ProjectRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void add(Project project) {
        entityManager.persist(new ProjectEntity(project.id(), project.name(), project.description()));
        Constraints.flush(entityManager);
    }

    @Override
    public Optional<Project> find(UUID id) {
        return Optional.ofNullable(entityManager.find(ProjectEntity.class, id)).map(this::toDomain);
    }

    @Override
    public List<Project> findAll() {
        return entityManager.createQuery("select p from ProjectEntity p order by lower(p.name)", ProjectEntity.class)
                .getResultStream().map(this::toDomain).toList();
    }

    @Override
    public void lock(UUID first, UUID second) {
        // Un orden fijo evita interbloqueos entre operaciones sobre los mismos proyectos.
        entityManager.createNativeQuery(
                        "select id from contractguard.project where id in (:first, :second) order by id for update")
                .setParameter("first", first).setParameter("second", second).getResultList();
        // Lo leído antes del bloqueo pudo cambiar mientras se esperaba.
        entityManager.refresh(entityManager.find(ProjectEntity.class, first));
        entityManager.refresh(entityManager.find(ProjectEntity.class, second));
    }

    @Override
    public void relate(UUID first, UUID second) {
        entityManager.createNativeQuery("""
                        insert into contractguard.project_relation (project_a_id, project_b_id)
                        values (least(cast(:first as uuid), cast(:second as uuid)),
                                greatest(cast(:first as uuid), cast(:second as uuid)))
                        on conflict do nothing
                        """)
                .setParameter("first", first).setParameter("second", second).executeUpdate();
    }

    @Override
    public void unrelate(UUID first, UUID second) {
        entityManager.createNativeQuery("""
                        delete from contractguard.project_relation
                        where project_a_id = least(cast(:first as uuid), cast(:second as uuid))
                          and project_b_id = greatest(cast(:first as uuid), cast(:second as uuid))
                        """)
                .setParameter("first", first).setParameter("second", second).executeUpdate();
    }

    @Override
    public List<Project> findByConnection(UUID connectionId) {
        return entityManager.createQuery(
                        "select p from ProjectEntity p where p.githubConnectionId = :id order by p.name",
                        ProjectEntity.class)
                .setParameter("id", connectionId).getResultStream().map(this::toDomain).toList();
    }

    @Override
    public void assignConnection(UUID projectId, UUID connectionId) {
        entityManager.find(ProjectEntity.class, projectId).githubConnectionId = connectionId;
        entityManager.flush();
    }

    private Project toDomain(ProjectEntity entity) {
        return new Project(entity.id, entity.name, entity.description, relatedTo(entity.id),
                entity.githubConnectionId);
    }

    @SuppressWarnings("unchecked")
    private List<UUID> relatedTo(UUID id) {
        Stream<UUID> related = entityManager.createNativeQuery("""
                        select project_b_id from contractguard.project_relation where project_a_id = :id
                        union all
                        select project_a_id from contractguard.project_relation where project_b_id = :id
                        order by 1
                        """, UUID.class)
                .setParameter("id", id).getResultStream();
        return related.toList();
    }
}
