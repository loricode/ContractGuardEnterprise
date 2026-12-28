package com.contractguard.infrastructure.github;

import com.contractguard.domain.registry.GithubConnection;

/** Obtiene el token de una conexión desde el almacén de secretos. */
public interface GithubTokens {

    String tokenFor(GithubConnection connection);
}
