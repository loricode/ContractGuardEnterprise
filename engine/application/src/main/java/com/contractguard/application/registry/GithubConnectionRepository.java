package com.contractguard.application.registry;

import com.contractguard.domain.registry.GithubConnection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GithubConnectionRepository {

    /** @throws com.contractguard.application.ConflictException si el nombre ya existe */
    void add(GithubConnection connection);

    Optional<GithubConnection> find(UUID id);

    List<GithubConnection> findAll();

    /** Bloquea la conexión hasta el fin de la transacción. */
    void lock(UUID id);
}
