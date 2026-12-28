package com.contractguard.application.github;

import com.contractguard.domain.registry.GithubConnection;
import java.util.Optional;

/** Operaciones de GitHub que necesita ContractGuard. Todas lanzan {@link GithubUnavailableException} si fallan. */
public interface PullRequestGateway {

    /** @return el archivo en ese commit, o vacío si no existe */
    Optional<String> readFile(GithubConnection connection, String repository, String path, String sha);

    String currentHeadSha(GithubConnection connection, String repository, int pullRequest);

    void publishStatus(GithubConnection connection, Publication.CommitStatus status);

    /** Actualiza el comentario propio del Pull Request o lo crea si no existe. */
    void publishComment(GithubConnection connection, Publication.Comment comment);
}
