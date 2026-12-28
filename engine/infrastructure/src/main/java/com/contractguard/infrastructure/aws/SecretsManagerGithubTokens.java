package com.contractguard.infrastructure.aws;

import com.contractguard.application.github.GithubUnavailableException;
import com.contractguard.domain.registry.GithubConnection;
import com.contractguard.infrastructure.github.GithubTokens;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
class SecretsManagerGithubTokens implements GithubTokens {

    private static final Duration CACHE = Duration.ofMinutes(1);

    private record Cached(String token, Instant expiresAt) {

        @Override
        public String toString() {
            return "Cached[***]";
        }
    }

    private final Map<UUID, Cached> cache = new ConcurrentHashMap<>();
    private final SecretsManagerClient secrets;
    private final JsonMapper json;

    SecretsManagerGithubTokens(@Lazy SecretsManagerClient secrets, JsonMapper json) {
        this.secrets = secrets;
        this.json = json;
    }

    @Override
    public String tokenFor(GithubConnection connection) {
        var cached = cache.get(connection.id());
        if (cached == null || cached.expiresAt().isBefore(Instant.now())) {
            cached = new Cached(read(connection), Instant.now().plus(CACHE));
            cache.put(connection.id(), cached);
        }
        return cached.token();
    }

    private String read(GithubConnection connection) {
        try {
            var secret = secrets.getSecretValue(request -> request.secretId(connection.secretRef())).secretString();
            var token = json.readTree(secret).path("token").asString("");
            if (!token.isEmpty()) {
                return token;
            }
        } catch (JacksonException exception) {
            // Sin la causa: su mensaje podría incluir parte del secreto.
            throw new GithubUnavailableException("El secreto de " + connection.name() + " no es JSON válido");
        } catch (SdkException exception) {
            throw new GithubUnavailableException("No se pudo leer el secreto de " + connection.name(), exception);
        }
        throw new GithubUnavailableException("El secreto de " + connection.name() + " no contiene el token");
    }
}
