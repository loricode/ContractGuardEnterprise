package com.contractguard.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.contractguard.bootstrap.config.ApiProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/** Consultas del dashboard. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InsightApiTest {

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private ApiProperties properties;
    @Autowired
    private JdbcTemplate jdbc;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private ApiClient api;
    private String project;
    private String service;

    @BeforeEach
    void register() {
        api = new ApiClient(port, properties.apiKey());
        project = project("Ventas");
        service = service(project, "customer-api");
    }

    @Test
    void calculatesCompatibilityOfTheLastThirtyDays() {
        for (int i = 0; i < 6; i++) {
            decided(service, "PASSED", 0, false, 1);
        }
        decided(service, "WARNING", 30, false, 9);
        var other = service(project, "billing");
        decided(service, "BLOCKED", 60, true, 9);
        var worst = decided(service, "BLOCKED", 80, true, 2);
        decided(other, "WARNING", 40, true, 2);
        undecided(service);
        decided(service, "BLOCKED", 100, true, 31);

        var summary = metrics(project);
        assertThat(summary.get("compatibilityPercentage").asInt()).isEqualTo(70);
        assertThat(summary.get("passed").asInt()).isEqualTo(6);
        assertThat(summary.get("warning").asInt()).isEqualTo(2);
        assertThat(summary.get("blocked").asInt()).isEqualTo(2);
        assertThat(summary.get("undecided").asInt()).isEqualTo(1);

        var weeks = summary.get("weeks");
        assertThat(weeks.size()).isBetween(5, 6);
        int analyses = 0;
        for (var week : weeks) {
            analyses += week.get("analyses").asInt();
            assertThat(week.get("compatibilityPercentage").isNull()).isEqualTo(week.get("analyses").asInt() == 0);
        }
        assertThat(analyses).isEqualTo(10);

        var riskiest = summary.get("riskiestServices");
        assertThat(riskiest).hasSize(2);
        assertThat(riskiest.get(0).get("analysisId").asString()).isEqualTo(worst);
        assertThat(riskiest.get(0).get("riskScore").asInt()).isEqualTo(80);
    }

    @Test
    void doesNotInventAPercentageWithoutData() {
        undecided(service);
        var summary = metrics(project);
        assertThat(summary.get("compatibilityPercentage").isNull()).isTrue();
        assertThat(summary.get("riskiestServices")).isEmpty();
    }

    @Test
    void neverRoundsUpToOneHundred() {
        for (int i = 0; i < 199; i++) {
            decided(service, "PASSED", 0, false, 1);
        }
        decided(service, "BLOCKED", 50, true, 1);
        assertThat(metrics(project).get("compatibilityPercentage").asInt()).isEqualTo(99);
    }

    @Test
    void filtersTheHistoryByProjectServiceAndDecision() {
        var related = project("Facturación");
        var billing = service(related, "billing-service");
        var own = decided(service, "PASSED", 0, false, 1);
        var foreign = decided(billing, "BLOCKED", 60, true, 2);
        var pending = undecided(service);

        assertThat(history("projectId=" + project)).containsExactly(pending, own);
        assertThat(history("projectId=" + project + "&projectId=" + related)).containsExactly(pending, own, foreign);
        assertThat(history("serviceId=" + billing)).containsExactly(foreign);
        assertThat(history("projectId=" + project + "&decision=PASSED")).containsExactly(own);
        assertThat(api.get("/api/v1/analyses?decision=NADA").status()).isEqualTo(400);
        assertThat(metrics(project + "&projectId=" + related).get("blocked").asInt()).isEqualTo(1);
    }

    @Test
    void pagesWithoutRepeatingOrLosingAnalysesOfTheSameInstant() {
        var expected = new ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            expected.add(decided(service, "PASSED", 0, false, 1));
        }
        jdbc.update("update contractguard.analysis set created_at = date_trunc('day', now()) where service_id = ?::uuid",
                service);
        var found = new ArrayList<String>();
        var page = history("limit=2&serviceId=" + service);
        while (!page.isEmpty()) {
            assertThat(page).hasSizeLessThanOrEqualTo(2);
            found.addAll(page);
            page = history("limit=2&serviceId=" + service + "&before=" + page.get(page.size() - 1));
        }
        assertThat(found).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void listsAllDependencies() {
        var consumer = service(project, "web");
        api.post("/api/v1/services/" + service + "/contracts",
                Map.of("content", RegistryApiTest.contract("{\"id\": {\"type\": \"string\"}}")));
        api.put("/api/v1/services/" + consumer + "/dependencies/" + service,
                Map.of("operations", List.of(Map.of("method", "GET", "path", "/customers/{id}"))));

        assertThat(api.get("/api/v1/dependencies").body()).anySatisfy(dependency -> {
            assertThat(dependency.get("consumerId").asString()).isEqualTo(consumer);
            assertThat(dependency.get("providerId").asString()).isEqualTo(service);
        });
    }

    private String project(String name) {
        return api.post("/api/v1/projects", Map.of("name", name + "-" + suffix)).id();
    }

    private String service(String projectId, String name) {
        return api.post("/api/v1/services", Map.of("projectId", projectId, "name", name + "-" + suffix,
                "ownerTeam", "equipo", "criticality", "HIGH")).id();
    }

    private JsonNode metrics(String projectIds) {
        return api.get("/api/v1/metrics/compatibility?projectId=" + projectIds).body();
    }

    private List<String> history(String query) {
        var ids = new ArrayList<String>();
        api.get("/api/v1/analyses?" + query).body().forEach(node -> ids.add(node.get("id").asString()));
        return ids;
    }

    private String decided(String serviceId, String decision, int score, boolean breaking, int daysAgo) {
        return jdbc.queryForObject("""
                insert into contractguard.analysis (service_id, pull_request_number, base_sha, head_sha, status,
                    decision, risk_score, risk_level, has_breaking, result, created_at, completed_at)
                values (?::uuid, 1, ?, ?, 'COMPLETED', ?, ?, ?, ?, '{}', now() - make_interval(days => ?), now())
                returning id::text""", String.class, serviceId, sha(), sha(), decision, score,
                score < 25 ? "LOW" : score < 50 ? "MEDIUM" : score < 75 ? "HIGH" : "CRITICAL", breaking, daysAgo);
    }

    private String undecided(String serviceId) {
        return jdbc.queryForObject("""
                insert into contractguard.analysis (service_id, pull_request_number, base_sha, head_sha)
                values (?::uuid, 1, ?, ?) returning id::text""", String.class, serviceId, sha(), sha());
    }

    private static String sha() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "").substring(0, 40);
    }
}
