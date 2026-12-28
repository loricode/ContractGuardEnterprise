package com.contractguard.infrastructure.github;

import com.contractguard.application.github.GithubUnavailableException;
import com.contractguard.application.github.Publication;
import com.contractguard.application.github.PullRequestGateway;
import com.contractguard.domain.registry.GithubConnection;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Adaptador de la API REST de GitHub. */
@Component
class GithubRestGateway implements PullRequestGateway {

    static final String MARKER = "<!-- contractguard:quality-gate -->";
    private static final String CONTEXT = "contractguard/quality-gate";
    private static final String JSON_TYPE = "application/vnd.github+json";
    private static final String RAW_TYPE = "application/vnd.github.raw+json";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    /** Holgado: el lector de contratos aplica después su propio límite, con un error claro. */
    private static final int MAX_RESPONSE_BYTES = 20 * 1024 * 1024;
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 50;

    private record Reply(int status, byte[] body) {
    }

    // Sin redirecciones: el token no debe viajar a otro servidor.
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final GithubTokens tokens;
    private final JsonMapper json;

    GithubRestGateway(GithubTokens tokens, JsonMapper json) {
        this.tokens = tokens;
        this.json = json;
    }

    @Override
    public Optional<String> readFile(GithubConnection connection, String repository, String path, String sha) {
        var reply = send(connection, "GET",
                repositoryPath(repository) + "/contents/" + encodePath(path) + "?ref=" + encode(sha), null, RAW_TYPE);
        if (reply.status() == 404) {
            return Optional.empty();
        }
        return Optional.of(new String(expect(reply, 200, "leer el contrato"), StandardCharsets.UTF_8));
    }

    @Override
    public String currentHeadSha(GithubConnection connection, String repository, int pullRequest) {
        var sha = getJson(connection, repositoryPath(repository) + "/pulls/" + pullRequest, "leer el Pull Request")
                .path("head").path("sha").asString("");
        if (sha.isEmpty()) {
            throw new GithubUnavailableException("GitHub no indicó el commit actual del Pull Request");
        }
        return sha;
    }

    @Override
    public void publishStatus(GithubConnection connection, Publication.CommitStatus status) {
        var body = Map.of("state", status.state().name().toLowerCase(Locale.ROOT), "context", CONTEXT,
                "description", status.description(), "target_url", status.targetUrl());
        expect(send(connection, "POST", repositoryPath(status.repository()) + "/statuses/" + encode(status.sha()),
                body, JSON_TYPE), 201, "publicar el estado");
    }

    @Override
    public void publishComment(GithubConnection connection, Publication.Comment comment) {
        var body = Map.of("body", MARKER + "\n" + comment.body());
        var issues = repositoryPath(comment.repository()) + "/issues/";
        var existing = findOwnComment(connection, issues + comment.pullRequest() + "/comments");
        if (existing.isPresent()) {
            expect(send(connection, "PATCH", issues + "comments/" + existing.get(), body, JSON_TYPE),
                    200, "actualizar el comentario");
        } else {
            expect(send(connection, "POST", issues + comment.pullRequest() + "/comments", body, JSON_TYPE),
                    201, "crear el comentario");
        }
    }

    /** Exige también el autor: otra persona podría copiar la marca en su comentario. */
    private Optional<Long> findOwnComment(GithubConnection connection, String path) {
        var login = getJson(connection, "/user", "identificar al autor").path("login").asString("");
        for (int page = 1; page <= MAX_PAGES; page++) {
            var comments = getJson(connection, path + "?per_page=" + PAGE_SIZE + "&page=" + page,
                    "leer los comentarios");
            for (var comment : comments) {
                if (comment.path("body").asString("").startsWith(MARKER)
                        && comment.path("user").path("login").asString("").equals(login)) {
                    return Optional.of(comment.get("id").asLong());
                }
            }
            if (comments.size() < PAGE_SIZE) {
                break;
            }
        }
        return Optional.empty();
    }

    private JsonNode getJson(GithubConnection connection, String path, String action) {
        try {
            return json.readTree(expect(send(connection, "GET", path, null, JSON_TYPE), 200, action));
        } catch (JacksonException exception) {
            throw new GithubUnavailableException("Respuesta ilegible de GitHub al " + action, exception);
        }
    }

    private static byte[] expect(Reply reply, int status, String action) {
        if (reply.status() != status) {
            throw new GithubUnavailableException("GitHub respondió " + reply.status() + " al " + action);
        }
        return reply.body();
    }

    private Reply send(GithubConnection connection, String method, String path, Object body, String accept) {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body));
        var request = HttpRequest.newBuilder(URI.create(connection.apiUrl() + path)).timeout(TIMEOUT)
                .method(method, publisher)
                .header("Authorization", "Bearer " + tokens.tokenFor(connection))
                .header("Accept", accept)
                .header("Content-Type", "application/json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "ContractGuard")
                .build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = response.body()) {
                var content = stream.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (content.length > MAX_RESPONSE_BYTES) {
                    throw new GithubUnavailableException("La respuesta de GitHub supera el tamaño admitido");
                }
                return new Reply(response.statusCode(), content);
            }
        } catch (IOException exception) {
            throw new GithubUnavailableException("No se pudo conectar con GitHub", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GithubUnavailableException("Conexión con GitHub interrumpida", exception);
        }
    }

    private static String repositoryPath(String repository) {
        return "/repos/" + encodePath(repository);
    }

    private static String encodePath(String path) {
        return Arrays.stream(path.split("/")).filter(segment -> !segment.isEmpty()).map(segment -> {
            if (segment.equals(".") || segment.equals("..")) {
                throw new GithubUnavailableException("Ruta no admitida: " + path);
            }
            return encode(segment);
        }).collect(Collectors.joining("/"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
