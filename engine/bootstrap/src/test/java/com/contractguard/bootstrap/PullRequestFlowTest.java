package com.contractguard.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.contractguard.application.github.AnalyzePullRequest;
import com.contractguard.application.github.GithubUnavailableException;
import com.contractguard.application.github.PullRequestEvent;
import com.contractguard.application.github.PullRequestEvent.Action;
import com.contractguard.bootstrap.ApiClient.Reply;
import com.contractguard.bootstrap.FakeGithub.Status;
import com.contractguard.bootstrap.config.ApiProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Del evento de Pull Request a lo publicado en GitHub, con PostgreSQL y HTTP reales. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PullRequestFlowTest {

    private static final String PATH = "api/openapi.json";
    private static final String V1 = RegistryApiTest.contract("""
            {"id": {"type": "string"}, "email": {"type": "string"}}""");
    private static final String V2 = RegistryApiTest.contract("""
            {"id": {"type": "string"}}""");
    private static final String V3 = RegistryApiTest.contract("""
            {"id": {"type": "string"}, "email": {"type": "string"}, "phone": {"type": "string"}}""");

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private ApiProperties properties;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private FakeGithub github;
    @Autowired
    private AnalyzePullRequest analyzer;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String repository = "demo/customers-" + suffix;
    private final String base = sha();
    private ApiClient api;
    private String project;
    private String connection;
    private String provider;

    @BeforeEach
    void register() {
        api = new ApiClient(port, properties.apiKey());
        project = project("Ventas");
        connection = connection("conexion");
        assertThat(assign(project, connection).status()).isEqualTo(200);
        provider = service("customer-api", repository);
        var consumer = service("billing", null);
        api.post("/api/v1/services/" + provider + "/contracts", Map.of("content", V1));
        assertThat(api.put("/api/v1/services/" + consumer + "/dependencies/" + provider, Map.of("operations", List.of(
                Map.of("method", "GET", "path", "/customers/{id}", "fields", List.of("response.email")))))
                .status()).isEqualTo(200);
        commit(base, V1);
    }

    // ------------------------------------------------------------ conexiones

    @Test
    void sharesAConnectionOnlyBetweenRelatedProjects() {
        var other = project("Facturación");
        assertThat(assign(other, connection).status()).isEqualTo(409);

        var relation = "/api/v1/projects/" + project + "/relations/" + other;
        api.put(relation, null);
        assertThat(assign(other, connection).body().get("githubConnectionId").asString()).isEqualTo(connection);
        assertThat(api.delete(relation).status()).isEqualTo(409);

        assertThat(api.delete("/api/v1/projects/" + other + "/github-connection").status()).isEqualTo(200);
        assertThat(api.delete(relation).status()).isEqualTo(200);
    }

    @Test
    void usesASharedConnectionForTheRepositoriesOfEveryRelatedProject() {
        var other = project("Facturación");
        api.put("/api/v1/projects/" + project + "/relations/" + other, null);
        assertThat(assign(other, connection).status()).isEqualTo(200);
        var invoices = "demo/invoices-" + suffix;
        assertThat(api.post("/api/v1/services", Map.of("projectId", other, "name", "invoices-" + suffix,
                "ownerTeam", "equipo", "criticality", "HIGH", "repository", invoices, "contractPath", PATH)).status())
                .isEqualTo(201);

        var head = sha();
        github.files.put(head + ":" + PATH, V2);
        github.heads.put(invoices, head);
        analyzer.handle(new PullRequestEvent(UUID.randomUUID().toString(), UUID.fromString(connection), invoices, 3,
                Action.OPENED, base, head, null, null, "main", "main"));
        var own = commit(V1);
        analyzer.handle(opened(own));

        awaitState(head, "success");
        awaitState(own, "success");
        assertThat(github.statuses).filteredOn(status -> List.of(head, own).contains(status.sha()))
                .extracting(Status::token).containsOnly("conexion-" + suffix);
    }

    @Test
    void validatesConnectionsAndRequiresTheKey() {
        for (var url : List.of("ftp://github.com", "https://user:clave@github.com", "no-es-url")) {
            assertThat(api.post("/api/v1/github-connections", Map.of("name", "x" + suffix, "apiUrl", url)).status())
                    .isEqualTo(400);
        }
        assertThat(new ApiClient(port, null).post("/api/v1/github-connections", Map.of("name", "y" + suffix)).status())
                .isEqualTo(401);
        var created = api.post("/api/v1/github-connections", Map.of("name", "z" + suffix));
        assertThat(created.body().get("apiUrl").asString()).isEqualTo("https://api.github.com");
        assertThat(created.body().get("secretRef").asString()).isEqualTo("contractguard/github/" + created.id());
        assertThat(assign(project, UUID.randomUUID().toString()).status()).isEqualTo(404);
    }

    // ------------------------------------------------------------ análisis

    @Test
    void blocksThePullRequestThatBreaksARunningService() {
        var head = commit(V2);
        analyzer.handle(opened(head));

        awaitState(head, "failure");
        assertThat(github.statusesOf(head)).extracting(Status::state).containsExactly("pending", "failure");
        assertThat(github.statusesOf(head)).extracting(Status::token).containsOnly("conexion-" + suffix);
        awaitComments(1);
        assertThat(comment()).contains("bloqueado", "(alto)", "billing-" + suffix, "response.email", head.substring(0, 7));

        var analysis = api.get("/api/v1/analyses/" + analysisId(head)).body();
        assertThat(analysis.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(analysis.get("report").get("decision").asString()).isEqualTo("BLOCKED");
        assertThat(analysis.get("report").get("affectedServices")).hasSize(1);

        // El resultado es una fotografía: un cambio posterior en el registro no lo altera.
        var consumer = analysis.get("report").get("affectedServices").get(0).get("service").get("id").asString();
        assertThat(api.put("/api/v1/services/" + consumer, Map.of("ownerTeam", "equipo", "criticality", "LOW",
                "status", "RETIRED")).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/analyses/" + analysisId(head)).body()).isEqualTo(analysis);
    }

    @Test
    void repeatedAndSimultaneousDeliveriesProduceOneAnalysisAndOneComment() {
        var event = opened(commit(V2));
        CompletableFuture.allOf(CompletableFuture.runAsync(() -> analyzer.handle(event)),
                CompletableFuture.runAsync(() -> analyzer.handle(event))).join();
        awaitState(event.headSha(), "failure");
        analyzer.handle(event);
        awaitNothingPending();

        assertThat(count("analysis")).isEqualTo(1);
        assertThat(github.comments.get(repository)).hasSize(1);
        assertThat(github.statusesOf(event.headSha())).last().extracting(Status::state).isEqualTo("failure");
    }

    @Test
    void aNewCommitUpdatesTheCommentAndForeignCommentsAreRespected() {
        var foreign = new FakeGithub.Comment(1, "persona", "<!-- contractguard:quality-gate -->\ncopiado");
        github.comments.put(repository, new java.util.concurrent.CopyOnWriteArrayList<>(List.of(foreign)));
        var first = commit(V2);
        analyzer.handle(opened(first));
        awaitComments(2);

        var second = commit(V3);
        analyzer.handle(event(Action.SYNCHRONIZE, second, null, null));
        awaitState(second, "success");
        awaitNothingPending();

        assertThat(github.comments.get(repository)).hasSize(2).first().isEqualTo(foreign);
        assertThat(comment()).contains("aprobado", second.substring(0, 7)).doesNotContain(first.substring(0, 7));
    }

    @Test
    void aLateResultPublishesItsStatusButNotTheComment() {
        var old = commit(V2);
        commit(V3);
        analyzer.handle(opened(old));

        awaitState(old, "failure");
        awaitNothingPending();
        assertThat(github.comments.get(repository)).isNull();
    }

    @Test
    void approvesUnchangedAndNewContractsAndBlocksDeletedOnes() {
        var unchanged = commit(V1);
        analyzer.handle(opened(unchanged));
        awaitState(unchanged, "success");
        assertThat(github.statusesOf(unchanged)).last().extracting(Status::description).asString()
                .contains("No hay cambios");

        var deleted = commit((String) null);
        analyzer.handle(opened(deleted));
        awaitState(deleted, "failure");

        github.files.remove(base + ":" + PATH);
        var created = commit(V2);
        analyzer.handle(opened(created));
        awaitState(created, "success");
        assertThat(github.statusesOf(created)).last().extracting(Status::description).asString()
                .contains("contrato nuevo");
    }

    @Test
    void neverApprovesWhatItCannotAnalyze() {
        var invalid = commit("openapi: 3.0.3");
        analyzer.handle(opened(invalid));
        awaitState(invalid, "failure");

        github.files.remove(base + ":" + PATH);
        var missing = commit((String) null);
        analyzer.handle(opened(missing));
        awaitState(missing, "error");
        awaitNothingPending();
        assertThat(comment()).contains("no completado", "api/openapi.json");
        assertThat(github.statuses).filteredOn(status -> status.repository().equals(repository))
                .extracting(Status::state).doesNotContain("success");
    }

    // ------------------------------------------------------------ fallos

    @Test
    void explainsThatAContractIsTooComplexWithoutDeciding() {
        commit(base, entangled("string"));
        var head = commit(entangled("integer"));
        analyzer.handle(opened(head));

        awaitState(head, "error");
        awaitComments(1);
        assertThat(comment()).contains("no completado", "demasiados esquemas");
        assertThat(github.statusesOf(head)).extracting(Status::state).containsExactly("pending", "error");
        assertThat(api.get("/api/v1/analyses/" + analysisId(head)).body().get("report").isNull()).isTrue();
    }

    @Test
    void publishesWhenGithubRecoversWithoutRepeatingTheAnalysis() {
        github.rejecting.add(repository);
        var head = commit(V2);
        analyzer.handle(opened(head));
        await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject("""
                select max(p.attempts) from contractguard.publication p
                join contractguard.analysis a on a.id = p.analysis_id where a.head_sha = ?""", Integer.class, head) > 0);
        assertThat(github.statusesOf(head)).extracting(Status::state).containsExactly("pending");

        github.rejecting.clear();
        awaitState(head, "failure");
    }

    @Test
    void propagatesAnOutageSoThatTheEventIsRetried() {
        var broken = api.post("/api/v1/github-connections",
                Map.of("name", "caida-" + suffix, "apiUrl", "http://localhost:1")).id();
        assign(project, broken);
        connection = broken;
        var event = opened(commit(V2));

        assertThatThrownBy(() -> analyzer.handle(event)).isInstanceOf(GithubUnavailableException.class);
        assertThat(api.get("/api/v1/analyses/" + analysisId(event.headSha())).body().get("status").asString())
                .isEqualTo("PENDING");
    }

    @Test
    void anExhaustedEventEndsInErrorAndCanBeRecovered() {
        var event = opened(commit(V2));
        analyzer.giveUp(event);
        awaitState(event.headSha(), "error");
        assertThat(outcomes(event)).containsExactly("FAILED");

        analyzer.handle(event);
        awaitState(event.headSha(), "failure");
        analyzer.giveUp(event);
        awaitNothingPending();
        assertThat(github.statusesOf(event.headSha())).last().extracting(Status::state).isEqualTo("failure");
        assertThat(count("analysis")).isEqualTo(1);
    }

    @Test
    void ignoresUnknownRepositoriesAndOtherConnections() {
        var head = commit(V2);
        var foreign = new PullRequestEvent(UUID.randomUUID().toString(), UUID.fromString(connection("otra")),
                repository, 7, Action.OPENED, base, head, null, null, "main", "main");
        var unknown = new PullRequestEvent(UUID.randomUUID().toString(), UUID.fromString(connection),
                "demo/desconocido-" + suffix, 7, Action.OPENED, base, head, null, null, "main", "main");
        analyzer.handle(foreign);
        analyzer.handle(unknown);

        assertThat(outcomes(foreign)).containsExactly("IGNORED");
        assertThat(outcomes(unknown)).containsExactly("IGNORED");
        assertThat(github.statusesOf(head)).isEmpty();
        assertThat(count("analysis")).isZero();
    }

    // ------------------------------------------------------------ fusión

    @Test
    void aMergeUpdatesTheCurrentContractInOrder() {
        var now = Instant.now();
        var older = merged(commit(V2), now);
        var newer = merged(commit(V3), now.plusSeconds(60));

        analyzer.handle(event(Action.CLOSED, commit(V2), null, null));
        assertThat(revisions()).hasSize(1);

        analyzer.handle(newer);
        assertThat(revisions()).hasSize(2);
        // Entregas repetidas o atrasadas: la fusión más reciente sigue vigente.
        analyzer.handle(older);
        analyzer.handle(newer);
        assertThat(revisions()).hasSize(2);
        assertThat(api.get("/api/v1/services/" + provider + "/contracts/2").body().get("commitSha").asString())
                .isEqualTo(newer.mergeSha());
    }

    @Test
    void ignoresMergesIntoOtherBranches() {
        var sha = commit(V2);
        analyzer.handle(new PullRequestEvent(UUID.randomUUID().toString(), UUID.fromString(connection), repository, 7,
                Action.CLOSED, base, sha, sha, Instant.now(), "develop", "main"));
        assertThat(revisions()).hasSize(1);
    }

    // ------------------------------------------------------------ utilidades

    private String project(String name) {
        return api.post("/api/v1/projects", Map.of("name", name + "-" + suffix)).id();
    }

    private String connection(String name) {
        return api.post("/api/v1/github-connections",
                Map.of("name", name + "-" + suffix, "apiUrl", github.url())).id();
    }

    private Reply assign(String projectId, String connectionId) {
        return api.put("/api/v1/projects/" + projectId + "/github-connection/" + connectionId, null);
    }

    private String service(String name, String repositoryName) {
        var request = new HashMap<String, Object>(Map.of("projectId", project, "name", name + "-" + suffix,
                "ownerTeam", "equipo", "criticality", "HIGH"));
        if (repositoryName != null) {
            request.put("repository", repositoryName);
            request.put("contractPath", PATH);
        }
        return api.post("/api/v1/services", request).id();
    }

    /** Cada esquema referencia a todos: los caminos posibles crecen de forma factorial. */
    private static String entangled(String leafType) {
        var references = IntStream.range(0, 15)
                .mapToObj(i -> "\"p%d\": {\"$ref\": \"#/components/schemas/S%d\"}".formatted(i, i))
                .collect(Collectors.joining(", "));
        var schemas = IntStream.range(0, 15).mapToObj(i -> """
                "S%d": {"type": "object", "properties": {"leaf": {"type": "%s"}, %s}}"""
                .formatted(i, leafType, references)).collect(Collectors.joining(", "));
        return """
                {"openapi": "3.0.3", "info": {"title": "Enredado", "version": "1.0.0"},
                 "paths": {"/s": {"get": {"responses": {"200": {"description": "ok", "content": {"application/json": {
                   "schema": {"$ref": "#/components/schemas/S0"}}}}}}}},
                 "components": {"schemas": {%s}}}
                """.formatted(schemas);
    }

    private static String sha() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "").substring(0, 40);
    }

    private String commit(String content) {
        var sha = sha();
        commit(sha, content);
        return sha;
    }

    private void commit(String sha, String content) {
        if (content != null) {
            github.files.put(sha + ":" + PATH, content);
        }
        github.heads.put(repository, sha);
    }

    private PullRequestEvent opened(String head) {
        return event(Action.OPENED, head, null, null);
    }

    private PullRequestEvent merged(String sha, Instant at) {
        return event(Action.CLOSED, sha, sha, at);
    }

    private PullRequestEvent event(Action action, String head, String mergeSha, Instant mergedAt) {
        return new PullRequestEvent(UUID.randomUUID().toString(), UUID.fromString(connection), repository, 7,
                action, base, head, mergeSha, mergedAt, "main", "main");
    }

    private void awaitState(String sha, String state) {
        await().atMost(Duration.ofSeconds(15)).until(() -> github.statusesOf(sha).stream()
                .anyMatch(status -> status.state().equals(state)));
    }

    private void awaitComments(int expected) {
        await().atMost(Duration.ofSeconds(15)).until(() ->
                github.comments.getOrDefault(repository, List.of()).size() == expected);
    }

    private void awaitNothingPending() {
        await().atMost(Duration.ofSeconds(15)).until(() -> jdbc.queryForObject("""
                select count(*) from contractguard.publication p
                join contractguard.analysis a on a.id = p.analysis_id
                where a.service_id = ?::uuid and p.status = 'PENDING'""", Long.class, provider) == 0);
    }

    private String comment() {
        var comments = github.comments.get(repository);
        return comments.get(comments.size() - 1).body();
    }

    private UUID analysisId(String head) {
        return jdbc.queryForObject("select id from contractguard.analysis where head_sha = ?", UUID.class, head);
    }

    private long count(String table) {
        return jdbc.queryForObject("select count(*) from contractguard." + table + " where service_id = ?::uuid",
                Long.class, provider);
    }

    private List<String> outcomes(PullRequestEvent event) {
        return jdbc.queryForList("select outcome from contractguard.webhook_event where delivery_id = ?",
                String.class, event.deliveryId());
    }

    private tools.jackson.databind.JsonNode revisions() {
        return api.get("/api/v1/services/" + provider + "/contracts").body();
    }
}
