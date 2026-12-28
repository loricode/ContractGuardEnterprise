package com.contractguard.domain.registry;

import java.util.UUID;

/**
 * Acceso a GitHub de uno o varios proyectos relacionados. No contiene el token ni el secreto del webhook.
 *
 * @param secretRef nombre del secreto en el almacén de secretos
 */
public record GithubConnection(UUID id, String name, String apiUrl, String secretRef) {
}
