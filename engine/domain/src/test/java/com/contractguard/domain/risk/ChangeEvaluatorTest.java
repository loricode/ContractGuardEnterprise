package com.contractguard.domain.risk;

import static com.contractguard.domain.analysis.Severity.BREAKING;
import static com.contractguard.domain.analysis.Severity.COMPATIBLE;
import static com.contractguard.domain.analysis.Severity.WARNING;
import static com.contractguard.domain.impact.AffectedService.Kind.CONFIRMED;
import static com.contractguard.domain.impact.AffectedService.Kind.POTENTIAL;
import static com.contractguard.domain.impact.AffectedService.Kind.TRANSITIVE;
import static com.contractguard.domain.risk.GateResult.Decision.BLOCKED;
import static com.contractguard.domain.risk.GateResult.Decision.PASSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.Element;
import com.contractguard.domain.analysis.RecursiveLocation;
import com.contractguard.domain.analysis.Scope;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.impact.AffectedService;
import com.contractguard.domain.impact.DependencyGraph;
import com.contractguard.domain.impact.ServiceNode;
import com.contractguard.domain.registry.Criticality;
import com.contractguard.domain.registry.Dependency;
import com.contractguard.domain.registry.ServiceStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Impacto, riesgo y decisión sobre grafos pequeños. */
class ChangeEvaluatorTest {

    private static final OperationKey GET_CUSTOMER = OperationKey.of(HttpMethod.GET, "/customers/{id}");
    private static final OperationKey OTHER = OperationKey.of(HttpMethod.GET, "/other");

    private final List<ServiceNode> services = new ArrayList<>();
    private final List<Dependency> dependencies = new ArrayList<>();
    private final ServiceNode provider = service("customer-api", Criticality.CRITICAL, ServiceStatus.ACTIVE);

    // ------------------------------------------------------------ impacto directo

    @Test
    void confirmsConsumersThatDeclaredTheChangedField() {
        uses(active("billing"), provider, "response.email");
        uses(active("reports"), provider, "response.name");
        uses(active("legacy"), provider);

        assertThat(evaluate(removed("response.email")).impact().affected())
                .extracting(affected -> affected.service().name(), AffectedService::kind)
                .containsExactly(tuple("billing", CONFIRMED), tuple("legacy", POTENTIAL));
    }

    @ParameterizedTest
    @CsvSource({
        "response.address, response.address.city, true",
        "response.address.city, response.address, true",
        "response.items, response.items[].sku, true",
        "response.item, response.items, false",
        "response.items[].sku, response.items[].price, false",
        "response.email, response, true"
    })
    void relatesFieldsWithTheirParentsAndChildren(String declared, String changed, boolean affected) {
        uses(active("consumer"), provider, declared);
        assertThat(evaluate(removed(changed)).impact().affected()).hasSize(affected ? 1 : 0);
    }

    @ParameterizedTest
    @CsvSource({
        "response.name, true", "response.children[].name, true", "response.children[].children[].name, true",
        "response.children, true", "response.code, false", "response.children[].code, false"
    })
    void recognizesFieldsInsideRecursiveSchemas(String declared, boolean affected) {
        uses(active("consumer"), provider, declared);
        var comparison = new ContractComparison(List.of(removed("response.name")), List.of(),
                List.of(new RecursiveLocation(element("response.children[]"), element("response"))));

        assertThat(new ChangeEvaluator().evaluate(provider.id(), comparison, graph()).impact().affected())
                .hasSize(affected ? 1 : 0);
    }

    @Test
    void newRequiredInputAffectsEveryConsumerOfTheOperation() {
        uses(active("billing"), provider, "response.name");
        var change = new Change("field-presence", BREAKING,
                new Element(GET_CUSTOMER, "/customers/{id}", Scope.REQUEST, "request.country"), null, "string", "");

        assertThat(evaluate(change).impact().affected()).extracting(AffectedService::kind).containsExactly(CONFIRMED);
    }

    @Test
    void parameterChangesArePotentialBecauseTheirUseIsNotDeclared() {
        uses(active("billing"), provider, "response.name");
        var change = new Change("type", BREAKING, new Element(
                GET_CUSTOMER, "/customers/{id}", Scope.PARAMETER, "parameter.query.limit"), "a", "b", "");

        assertThat(evaluate(change).impact().affected()).extracting(AffectedService::kind).containsExactly(POTENTIAL);
    }

    @Test
    void ignoresOtherOperationsAndCompatibleChanges() {
        dependencies.add(new Dependency(active("billing").id(), provider.id(), OTHER, "/other", List.of(), null));
        uses(active("reports"), provider);

        assertThat(evaluate(change(COMPATIBLE, "response.extra")).impact().affected()).isEmpty();
        assertThat(evaluate(removed("response.email")).impact().affected())
                .extracting(affected -> affected.service().name()).containsExactly("reports");
    }

    @Test
    void recommendsTheRegisteredSuitePerConsumerAndOperation() {
        dependencies.add(new Dependency(active("billing").id(), provider.id(), GET_CUSTOMER, "/customers/{id}",
                List.of(), "billing-contract-tests"));

        assertThat(evaluate(removed("response.email"), removed("response.name")).impact().recommendedTests())
                .singleElement().satisfies(test -> {
                    assertThat(test.consumer()).isEqualTo("billing");
                    assertThat(test.path()).isEqualTo("/customers/{id}");
                    assertThat(test.suite()).isEqualTo("billing-contract-tests");
                });
    }

    // ------------------------------------------------------------ impacto transitivo

    @Test
    void followsTheShortestPathAndSurvivesCycles() {
        var billing = active("billing");
        var gateway = active("gateway");
        var portal = active("portal");
        uses(billing, provider);
        uses(gateway, billing);
        uses(portal, gateway);
        uses(portal, billing);
        uses(billing, portal);
        uses(provider, portal);

        assertThat(evaluate(removed("response.email")).impact().affected())
                .extracting(affected -> affected.service().name(), AffectedService::kind, AffectedService::path)
                .containsExactly(
                        tuple("billing", POTENTIAL, List.of("customer-api", "billing")),
                        tuple("gateway", TRANSITIVE, List.of("customer-api", "billing", "gateway")),
                        tuple("portal", TRANSITIVE, List.of("customer-api", "billing", "portal")));
    }

    @Test
    void retiredServicesAreNeitherAffectedNorPropagate() {
        var retired = service("old", Criticality.LOW, ServiceStatus.RETIRED);
        uses(retired, provider);
        uses(active("portal"), retired);

        var result = evaluate(removed("response.email"));

        assertThat(result.impact().affected()).isEmpty();
        assertThat(result.gate().decision()).isEqualTo(GateResult.Decision.WARNING);
    }

    // ------------------------------------------------------------ decisión

    @Test
    void blocksWhenARunningServiceIsAffected() {
        uses(active("billing"), provider, "response.email");

        var gate = evaluate(removed("response.email")).gate();

        assertThat(gate.decision()).isEqualTo(BLOCKED);
        assertThat(gate.reasons()).singleElement().asString()
                .contains("billing (Proyecto)", "GET /customers/{id} response.email");
    }

    @Test
    void blocksWhenARunningServiceIsReachedThroughOneInDevelopment() {
        var draft = service("draft", Criticality.LOW, ServiceStatus.DEVELOPMENT);
        uses(draft, provider);
        uses(active("portal"), draft);

        var gate = evaluate(removed("response.email")).gate();

        assertThat(gate.decision()).isEqualTo(BLOCKED);
        assertThat(gate.reasons()).singleElement().asString().contains("customer-api → draft → portal");
    }

    @Test
    void onlyWarnsWhenEveryAffectedServiceIsInDevelopment() {
        uses(service("draft", Criticality.CRITICAL, ServiceStatus.DEVELOPMENT), provider);

        var gate = evaluate(removed("response.email")).gate();

        assertThat(gate.decision()).isEqualTo(GateResult.Decision.WARNING);
        assertThat(gate.reasons()).singleElement().asString().contains("draft");
    }

    @Test
    void warnsAboutUnknownConsumersWhenNobodyRegisteredIsAffected() {
        var gate = evaluate(removed("response.email")).gate();

        assertThat(gate.decision()).isEqualTo(GateResult.Decision.WARNING);
        assertThat(gate.reasons()).singleElement().asString().contains("sin registrar");
    }

    @Test
    void aWarningDoesNotBlockEvenIfAnotherConsumerIsBroken() {
        var draft = service("draft", Criticality.LOW, ServiceStatus.DEVELOPMENT);
        uses(draft, provider, "response.email");
        uses(active("billing"), provider, "response.status");

        var result = evaluate(removed("response.email"), change(WARNING, "response.status"));

        assertThat(result.gate().decision()).isEqualTo(GateResult.Decision.WARNING);
        assertThat(result.impact().affected())
                .extracting(affected -> affected.service().name(), AffectedService::severity)
                .containsExactly(tuple("billing", WARNING), tuple("draft", BREAKING));
    }

    @Test
    void aDirectWarningDoesNotHideATransitiveBreakingImpact() {
        var draft = service("draft", Criticality.LOW, ServiceStatus.DEVELOPMENT);
        var portal = active("portal");
        uses(draft, provider, "response.email");
        uses(portal, provider, "response.status");
        uses(portal, draft);

        var result = evaluate(removed("response.email"), change(WARNING, "response.status"));

        assertThat(result.gate().decision()).isEqualTo(BLOCKED);
        assertThat(result.impact().affected()).filteredOn(affected -> affected.service().equals(portal))
                .singleElement().satisfies(affected -> {
                    assertThat(affected.isDirect()).isTrue();
                    assertThat(affected.path()).containsExactly("customer-api", "draft", "portal");
                });
    }

    @Test
    void passesCompatibleChangesWithZeroRisk() {
        uses(active("billing"), provider);

        var result = evaluate(change(COMPATIBLE, "response.extra"));

        assertThat(result.gate().decision()).isEqualTo(PASSED);
        assertThat(result.risk().score()).isZero();
        assertThat(evaluate().gate().decision()).isEqualTo(PASSED);
    }

    // ------------------------------------------------------------ riesgo

    @Test
    void explainsTheScoreByFactor() {
        var first = service("a", Criticality.HIGH, ServiceStatus.ACTIVE);
        uses(first, provider);
        uses(service("b", Criticality.LOW, ServiceStatus.ACTIVE), provider);
        uses(service("c", Criticality.MEDIUM, ServiceStatus.ACTIVE), first);

        var risk = evaluate(removed("response.email")).risk();

        assertThat(risk.score()).isEqualTo(72);
        assertThat(risk.level()).isEqualTo(RiskLevel.HIGH);
        assertThat(risk.contributions()).extracting(RiskScore.Contribution::points).containsExactly(40, 12, 20);
    }

    @Test
    void capsTheScoreAtOneHundred() {
        for (int i = 0; i < 10; i++) {
            uses(service("s" + i, Criticality.CRITICAL, ServiceStatus.ACTIVE), provider);
        }
        assertThat(evaluate(removed("response.email")).risk().score()).isEqualTo(100);
    }

    @ParameterizedTest
    @CsvSource({"0,LOW", "24,LOW", "25,MEDIUM", "49,MEDIUM", "50,HIGH", "74,HIGH", "75,CRITICAL", "100,CRITICAL"})
    void assignsLevelsAtTheirLimits(int score, RiskLevel expected) {
        assertThat(RiskLevel.of(score)).isEqualTo(expected);
    }

    // ------------------------------------------------------------ utilidades

    private ChangeEvaluation evaluate(Change... changes) {
        return new ChangeEvaluator().evaluate(
                provider.id(), new ContractComparison(List.of(changes), List.of(), List.of()), graph());
    }

    private DependencyGraph graph() {
        return new DependencyGraph(services, dependencies);
    }

    private ServiceNode active(String name) {
        return service(name, Criticality.LOW, ServiceStatus.ACTIVE);
    }

    private ServiceNode service(String name, Criticality criticality, ServiceStatus status) {
        var service = new ServiceNode(UUID.randomUUID(), name, "Proyecto", criticality, status);
        services.add(service);
        return service;
    }

    private void uses(ServiceNode consumer, ServiceNode target, String... fields) {
        dependencies.add(new Dependency(
                consumer.id(), target.id(), GET_CUSTOMER, "/customers/{id}", List.of(fields), null));
    }

    private static Change removed(String location) {
        return new Change("field-presence", BREAKING, element(location), "string", null, "");
    }

    private static Change change(Severity severity, String location) {
        return new Change("enum-added", severity, element(location), null, "x", "");
    }

    private static Element element(String location) {
        return new Element(GET_CUSTOMER, "/customers/{id}", Scope.RESPONSE, location);
    }
}
