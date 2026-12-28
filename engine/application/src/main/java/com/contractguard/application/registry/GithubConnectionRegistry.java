package com.contractguard.application.registry;

import com.contractguard.application.ConflictException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.domain.registry.GithubConnection;
import com.contractguard.domain.registry.Project;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** Una conexión no se modifica: cambiar su URL enviaría un token existente a otro servidor. */
public class GithubConnectionRegistry {

    private static final String SECRET_PREFIX = "contractguard/github/";

    private final GithubConnectionRepository connections;
    private final ProjectRepository projects;
    private final UnitOfWork unitOfWork;

    public GithubConnectionRegistry(
            GithubConnectionRepository connections, ProjectRepository projects, UnitOfWork unitOfWork) {
        this.connections = connections;
        this.projects = projects;
        this.unitOfWork = unitOfWork;
    }

    public GithubConnection create(String name, String apiUrl) {
        return unitOfWork.execute(() -> {
            var id = UUID.randomUUID();
            var connection = new GithubConnection(
                    id, name.strip(), apiUrl.replaceAll("/+$", ""), SECRET_PREFIX + id);
            connections.add(connection);
            return connection;
        });
    }

    public List<GithubConnection> list() {
        return unitOfWork.execute(connections::findAll);
    }

    /** Solo pueden compartir una conexión los proyectos relacionados entre sí. */
    public Project assign(UUID projectId, UUID connectionId) {
        return unitOfWork.execute(() -> {
            requireProject(projectId);
            if (connections.find(connectionId).isEmpty()) {
                throw new NotFoundException("No existe la conexión " + connectionId);
            }
            projects.lock(projectId, projectId);
            connections.lock(connectionId);
            var project = requireProject(projectId);
            var unrelated = projects.findByConnection(connectionId).stream()
                    .filter(other -> !project.canDependOn(other.id())).toList();
            if (!unrelated.isEmpty()) {
                throw new ConflictException("La conexión la usan proyectos no relacionados con " + project.name()
                        + ": " + unrelated.stream().map(Project::name).collect(Collectors.joining(", ")));
            }
            projects.assignConnection(projectId, connectionId);
            return requireProject(projectId);
        });
    }

    public Project unassign(UUID projectId) {
        return unitOfWork.execute(() -> {
            requireProject(projectId);
            projects.assignConnection(projectId, null);
            return requireProject(projectId);
        });
    }

    private Project requireProject(UUID id) {
        return projects.find(id).orElseThrow(() -> new NotFoundException("No existe el proyecto " + id));
    }
}
