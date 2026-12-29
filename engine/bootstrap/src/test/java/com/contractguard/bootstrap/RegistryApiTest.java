package com.contractguard.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.contractguard.bootstrap.ApiClient.Reply;
import com.contractguard.bootstrap.config.ApiProperties;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Recorrido completo por HTTP contra PostgreSQL, con el usuario restringido de la aplicación. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RegistryApiTest {

    private static final String V1 = contract("""
            {"customerId": {"type": "string"}, "name": {"type": "string"}, "email": {"type": "string"}}""");
    private static final String V2 = contract("""
            {"id": {"type": "integer"}, "name": {"type": "string"}}""");

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private ApiProperties properties;
    @Autowired
    private JdbcTemplate jdbc;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private ApiClient api;

    @BeforeEach
    void connect() {
        api = new ApiClient(port, properties.apiKey());
    }

    // ------------------------------------------------------------ clave de API

    @Test
    void rejectsChangesWithoutAValidKeyAndAllowsReads() {
        for (var key : new String[] {null, "clave-incorrecta-123"}) {
            var intruder = new ApiClient(port, key);
            assertThat(intruder.post("/api/v1/projects", Map.of("name", "x" + suffix)).status()).isEqualTo(401);
            assertThat(intruder.get("/api/v1/projects").status()).isEqualTo(200);
        }
        assertThat(api.get("/api/v1/projects").body().toString()).doesNotContain("x" + suffix);
    }

    // ------------------------------------------------------------ proyectos y servicios

    @Test
    void registersAServiceAsActiveByDefaultAndRejectsDuplicates() {
        var project = project("Ventas");
        var request = new HashMap<String, Object>(Map.of("projectId", project, "name", "api-" + suffix,
                "ownerTeam", "clientes", "criticality", "HIGH",
                "repository", "demo/api-" + suffix, "contractPath", "openapi.yaml"));

        var created = api.post("/api/v1/services", request);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("status").asString()).isEqualTo("ACTIVE");

        request.put("name", "API-" + suffix);
        request.put("repository", "demo/otro-" + suffix);
        assertConflict(api.post("/api/v1/services", request), "ese nombre");
        request.put("name", "otro-" + suffix);
        request.put("repository", "Demo/API-" + suffix);
        assertConflict(api.post("/api/v1/services", request), "repositorio");
        assertThat(api.get("/api/v1/services?projectId=" + project).body()).hasSize(1);

        request.put("repository", "demo/otro-" + suffix);
        assertThat(api.post("/api/v1/services", request).status()).isEqualTo(201);
        assertThat(api.get("/api/v1/services?projectId=" + project).body()).hasSize(2);
    }

    @Test
    void validatesInputWithReadableErrors() {
        var invalid = api.post("/api/v1/services", Map.of("name", " ", "repository", "sin-propietario"));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.body().get("errors").toString()).contains("projectId", "name", "criticality", "repository");

        assertThat(api.get("/api/v1/services/" + UUID.randomUUID()).status()).isEqualTo(404);
        assertThat(api.get("/api/v1/services/no-es-uuid").status()).isEqualTo(400);
        assertThat(api.post("/api/v1/services", Map.of("projectId", project("P"), "name", "s" + suffix,
                "ownerTeam", "t", "criticality", "LOW", "repository", "a/b")).status()).isEqualTo(400);
    }

    @Test
    void updatesTheOperationalStatus() {
        var service = service(project("P"), "s", "ACTIVE");
        var updated = api.put("/api/v1/services/" + service,
                Map.of("ownerTeam", "nuevo", "criticality", "LOW", "status", "RETIRED"));

        assertThat(updated.status()).isEqualTo(200);
        assertThat(api.get("/api/v1/services/" + service).body().get("status").asString()).isEqualTo("RETIRED");
        assertThat(api.put("/api/v1/services/" + service,
                Map.of("ownerTeam", "nuevo", "criticality", "LOW")).status()).isEqualTo(400);
    }

    @Test
    void relationsAreSymmetricAndDoNotExtendToThirdProjects() {
        var a = project("A");
        var b = project("B");
        var c = project("C");
        relate(a, b);
        relate(b, a);
        relate(b, c);

        assertThat(related(a)).containsExactly(b);
        assertThat(related(b)).containsExactlyInAnyOrder(a, c);
        assertThat(api.put("/api/v1/projects/" + a + "/relations/" + a, null).status()).isEqualTo(400);
    }

    // ------------------------------------------------------------ contratos

    @Test
    void createsRevisionsOnlyWhenTheContentChanges() {
        var service = service(project("P"), "s", "ACTIVE");

        assertThat(publish(service, V1).status()).isEqualTo(201);
        var reformatted = publish(service, V1.replaceAll("\\n\\s*", ""));
        assertThat(reformatted.status()).isEqualTo(200);
        assertThat(reformatted.body().get("number").asInt()).isEqualTo(1);
        assertThat(publish(service, V2).body().get("number").asInt()).isEqualTo(2);
        assertThat(publish(service, V1).body().get("number").asInt()).isEqualTo(3);

        assertThat(api.get("/api/v1/services/" + service + "/contracts").body()).hasSize(3);
        assertThat(api.get("/api/v1/services/" + service + "/contracts/1").body().get("content").asString())
                .isEqualTo(V1);
    }

    @Test
    void rejectsInvalidContractsWithoutCreatingARevision() {
        var service = service(project("P"), "s", "ACTIVE");
        var reply = publish(service, "openapi: 3.0.3");

        assertThat(reply.status()).isEqualTo(422);
        assertThat(reply.body().get("errors")).isNotEmpty();
        assertThat(api.get("/api/v1/services/" + service + "/contracts").body()).isEmpty();
    }

    @Test
    void simultaneousPublicationsProduceConsecutiveRevisions() throws Exception {
        var service = service(project("P"), "s", "ACTIVE");
        var replies = inParallel(8, index -> publish(service, contract(
                "{\"field" + index + "\": {\"type\": \"string\"}}")));

        assertThat(replies).extracting(Reply::status).containsOnly(201);
        assertThat(replies).extracting(reply -> reply.body().get("number").asInt())
                .containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7, 8);
    }

    // ------------------------------------------------------------ dependencias

    @Test
    void requiresRelatedProjectsToDeclareADependency() {
        var sales = project("Ventas");
        var billingProject = project("Facturación");
        var provider = service(sales, "customer-api", "ACTIVE");
        var consumer = service(billingProject, "billing", "ACTIVE");
        publish(provider, V1);

        assertConflict(declare(consumer, provider, "/customers/{id}", "response.email"), "no están relacionados");

        relate(sales, billingProject);
        assertThat(declare(consumer, provider, "/customers/{customerId}", "response.email").status()).isEqualTo(200);
        assertThat(api.get("/api/v1/services/" + provider + "/consumers").body().get(0).get("fields").toString())
                .isEqualTo("[\"response.email\"]");

        var relation = "/api/v1/projects/" + sales + "/relations/" + billingProject;
        assertConflict(api.delete(relation), "billing-" + suffix);
        assertThat(api.put("/api/v1/services/" + consumer + "/dependencies/" + provider,
                Map.of("operations", List.of())).status()).isEqualTo(200);
        assertThat(api.delete(relation).status()).isEqualTo(200);
        assertThat(related(sales)).isEmpty();
    }

    @Test
    void rejectsUnknownOperationsAndFieldsKeepingThePreviousDeclaration() {
        var project = project("P");
        var provider = service(project, "provider", "ACTIVE");
        var consumer = service(project, "consumer", "ACTIVE");
        assertConflict(declare(consumer, provider, "/customers/{id}"), "contrato publicado");
        publish(provider, V1);
        assertThat(declare(consumer, provider, "/customers/{id}", "response.email").status()).isEqualTo(200);

        assertThat(errors(declare(consumer, provider, "/unknown"))).contains("GET /unknown");
        assertThat(errors(declare(consumer, provider, "/customers/{id}", "response.emial"))).contains("response.emial");
        assertThat(errors(declare(consumer, provider, "/customers/{id}", "email"))).contains("mal formado");
        assertThat(errors(declare(consumer, consumer, "/customers/{id}"))).contains("sí mismo");
        assertThat(api.get("/api/v1/services/" + consumer + "/dependencies").body()).hasSize(1);
    }

    @Test
    void aRelationCannotBeRemovedWhileADependencyIsBeingDeclared() throws Exception {
        for (int round = 0; round < 5; round++) {
            var a = project("A" + round);
            var b = project("B" + round);
            relate(a, b);
            var provider = service(a, "provider" + round, "ACTIVE");
            var consumer = service(b, "consumer" + round, "ACTIVE");
            publish(provider, V1);

            var replies = inParallel(2, index -> index == 0
                    ? declare(consumer, provider, "/customers/{id}")
                    : api.delete("/api/v1/projects/" + a + "/relations/" + b));

            // Gana exactamente una: nunca queda una dependencia entre proyectos sin relación.
            assertThat(replies).extracting(Reply::status).containsExactlyInAnyOrder(200, 409);
        }
    }

    // ------------------------------------------------------------ evaluación

    @Test
    void blocksAChangeThatBreaksARunningServiceOfARelatedProject() {
        var sales = project("Ventas");
        var billingProject = project("Facturación");
        relate(sales, billingProject);
        var provider = service(sales, "customer-api", "ACTIVE");
        var consumer = service(billingProject, "billing", "ACTIVE");
        publish(provider, V1);
        declare(consumer, provider, "/customers/{id}", "response.email");

        var blocked = evaluate(provider, V2);
        assertThat(blocked.status()).isEqualTo(200);
        assertThat(blocked.body().get("decision").asString()).isEqualTo("BLOCKED");
        assertThat(blocked.body().get("reasons").toString()).contains("billing-" + suffix, "Facturación");
        assertThat(blocked.body().get("affectedServices")).hasSize(1);
        assertThat(blocked.body().get("recommendedTests")).hasSize(1);
        assertThat(blocked.body().get("risk").get("score").asInt()).isEqualTo(65);

        api.put("/api/v1/services/" + consumer,
                Map.of("ownerTeam", "t", "criticality", "HIGH", "status", "DEVELOPMENT"));
        assertThat(evaluate(provider, V2).body().get("decision").asString()).isEqualTo("WARNING");
        assertThat(evaluate(provider, V1).body().get("decision").asString()).isEqualTo("PASSED");
        assertThat(api.get("/api/v1/services/" + provider + "/contracts").body()).hasSize(1);
    }

    @Test
    void comparesTwoContractsWithoutAKeyAndWithoutSavingAnything() {
        var before = rows();
        var visitor = new ApiClient(port, null);

        var reply = visitor.post("/api/v1/contracts/comparisons", Map.of("base", V1, "head", V2));
        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.body().get("severity").asString()).isEqualTo("BREAKING");
        assertThat(reply.body().get("changes")).hasSize(3);
        assertThat(reply.body().get("possibleRenames")).hasSize(1);

        var invalid = visitor.post("/api/v1/contracts/comparisons", Map.of("base", "x", "head", V2));
        assertThat(invalid.status()).isEqualTo(422);
        assertThat(invalid.body().get("baseErrors")).isNotEmpty();
        assertThat(invalid.body().get("headErrors")).isEmpty();
        assertThat(rows()).isEqualTo(before);
    }

    @Test
    void rejectsOversizedRequests() {
        var reply = api.post("/api/v1/contracts/comparisons",
                Map.of("base", "x".repeat(5 * 1024 * 1024), "head", ""));
        assertThat(reply.status()).isEqualTo(413);
    }

    @Test
    void publishesItsOwnOpenApiDocument() {
        var document = api.get("/v3/api-docs");
        assertThat(document.status()).isEqualTo(200);
        assertThat(document.body().get("paths").toString()).contains("/api/v1/services/{serviceId}/evaluations");
        // ContractGuard debe poder analizar su propio contrato.
        var reply = api.post("/api/v1/contracts/comparisons",
                Map.of("base", document.body().toString(), "head", document.body().toString()));
        assertThat(reply.status()).as(String.valueOf(reply.body())).isEqualTo(200);
        assertThat(reply.body().get("changes")).isEmpty();
    }

    // ------------------------------------------------------------ utilidades

    private String project(String name) {
        return api.post("/api/v1/projects", Map.of("name", name + "-" + suffix)).id();
    }

    private String service(String project, String name, String status) {
        return api.post("/api/v1/services", Map.of("projectId", project, "name", name + "-" + suffix,
                "ownerTeam", "equipo", "criticality", "HIGH", "status", status)).id();
    }

    private void relate(String a, String b) {
        assertThat(api.put("/api/v1/projects/" + a + "/relations/" + b, null).status()).isEqualTo(200);
    }

    private List<String> related(String project) {
        var ids = new ArrayList<String>();
        api.get("/api/v1/projects/" + project).body().get("relatedProjectIds")
                .forEach(node -> ids.add(node.asString()));
        return ids;
    }

    private Reply publish(String service, String content) {
        return api.post("/api/v1/services/" + service + "/contracts", Map.of("content", content));
    }

    private Reply declare(String consumer, String provider, String path, String... fields) {
        return api.put("/api/v1/services/" + consumer + "/dependencies/" + provider, Map.of("operations",
                List.of(Map.of("method", "GET", "path", path, "fields", List.of(fields)))));
    }

    private Reply evaluate(String service, String content) {
        return new ApiClient(port, null).post(
                "/api/v1/services/" + service + "/evaluations", Map.of("content", content));
    }

    private long rows() {
        return jdbc.queryForObject("""
                select (select count(*) from contractguard.contract_revision)
                     + (select count(*) from contractguard.analysis)""", Long.class);
    }

    private static String errors(Reply reply) {
        assertThat(reply.status()).isEqualTo(400);
        return reply.body().get("errors").toString();
    }

    private static void assertConflict(Reply reply, String text) {
        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.body().get("detail").asString()).contains(text);
    }

    private interface Task {
        Reply run(int index);
    }

    private static List<Reply> inParallel(int count, Task task) throws Exception {
        var executor = Executors.newFixedThreadPool(count);
        try {
            var calls = new ArrayList<Callable<Reply>>();
            for (int i = 0; i < count; i++) {
                var index = i;
                calls.add(() -> task.run(index));
            }
            var replies = new ArrayList<Reply>();
            for (var future : executor.invokeAll(calls)) {
                replies.add(future.get());
            }
            return replies;
        } finally {
            executor.shutdownNow();
        }
    }

    static String contract(String properties) {
        return """
                {"openapi": "3.0.3", "info": {"title": "Customer API", "version": "1.0.0"},
                 "paths": {"/customers/{id}": {"get": {
                   "parameters": [{"name": "id", "in": "path", "required": true, "schema": {"type": "string"}}],
                   "responses": {"200": {"description": "ok", "content": {"application/json": {
                     "schema": {"type": "object", "properties": %s}}}}}}}}}
                """.formatted(properties);
    }
}
