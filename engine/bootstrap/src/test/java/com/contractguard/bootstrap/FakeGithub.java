package com.contractguard.bootstrap;

import com.contractguard.domain.registry.GithubConnection;
import com.contractguard.infrastructure.github.GithubTokens;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Servidor HTTP mínimo con los endpoints de GitHub; el token de cada conexión es su nombre. */
@Component
@Primary
class FakeGithub implements GithubTokens {

    record Status(String repository, String sha, String state, String description, String token) {
    }

    record Comment(long id, String author, String body) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpServer server;
    final Map<String, String> files = new ConcurrentHashMap<>();
    final Map<String, String> heads = new ConcurrentHashMap<>();
    final Map<String, List<Comment>> comments = new ConcurrentHashMap<>();
    final List<Status> statuses = new CopyOnWriteArrayList<>();
    /** Repositorios que solo aceptan el estado inicial, como si GitHub cayera durante el análisis. */
    final java.util.Set<String> rejecting = ConcurrentHashMap.newKeySet();

    FakeGithub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    @Override
    public String tokenFor(GithubConnection connection) {
        return connection.name();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    List<Status> statusesOf(String sha) {
        return statuses.stream().filter(status -> status.sha().equals(sha)).toList();
    }

    private void handle(HttpExchange exchange) throws IOException {
        var token = exchange.getRequestHeaders().getFirst("Authorization").replace("Bearer ", "");
        var parts = exchange.getRequestURI().getPath().split("/");
        var body = JSON.readTree(exchange.getRequestBody().readAllBytes());
        if (parts[1].equals("user")) {
            reply(exchange, 200, Map.of("login", "bot-" + token));
            return;
        }
        var repository = parts[2] + "/" + parts[3];
        switch (parts[4]) {
            case "contents" -> {
                var sha = exchange.getRequestURI().getQuery().replace("ref=", "");
                var path = String.join("/", List.of(parts).subList(5, parts.length));
                var file = files.get(sha + ":" + path);
                send(exchange, file == null ? 404 : 200, file == null ? "{}" : file);
            }
            case "pulls" -> reply(exchange, 200, Map.of("head", Map.of("sha", heads.get(repository))));
            case "statuses" -> {
                var state = body.get("state").asString();
                if (rejecting.contains(repository) && !state.equals("pending")) {
                    reply(exchange, 503, Map.of());
                    return;
                }
                statuses.add(new Status(repository, parts[5], state, body.get("description").asString(), token));
                reply(exchange, 201, Map.of());
            }
            case "issues" -> comments(exchange, repository, parts, token, body == null || !body.has("body")
                    ? null : body.get("body").asString());
            default -> reply(exchange, 404, Map.of());
        }
    }

    private void comments(HttpExchange exchange, String repository, String[] parts, String token, String text)
            throws IOException {
        var list = comments.computeIfAbsent(repository, key -> new CopyOnWriteArrayList<>());
        switch (exchange.getRequestMethod()) {
            case "GET" -> {
                var page = Integer.parseInt(exchange.getRequestURI().getQuery().replaceAll(".*[&?]?page=", ""));
                var views = new ArrayList<Map<String, Object>>();
                list.stream().skip((page - 1) * 100L).limit(100).forEach(comment -> views.add(Map.of(
                        "id", comment.id(), "body", comment.body(), "user", Map.of("login", comment.author()))));
                reply(exchange, 200, views);
            }
            case "POST" -> {
                list.add(new Comment(list.size() + 1L, "bot-" + token, text));
                reply(exchange, 201, Map.of());
            }
            default -> {
                var id = Integer.parseInt(parts[6]);
                list.set(id - 1, new Comment(id, "bot-" + token, text));
                reply(exchange, 200, Map.of());
            }
        }
    }

    private static void reply(HttpExchange exchange, int status, Object body) throws IOException {
        send(exchange, status, JSON.writeValueAsString(body));
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
