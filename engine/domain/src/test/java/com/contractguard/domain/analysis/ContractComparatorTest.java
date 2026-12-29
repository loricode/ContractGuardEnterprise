package com.contractguard.domain.analysis;

import static com.contractguard.domain.analysis.Contracts.JSON;
import static com.contractguard.domain.analysis.Contracts.contract;
import static com.contractguard.domain.analysis.Contracts.object;
import static com.contractguard.domain.analysis.Contracts.operation;
import static com.contractguard.domain.analysis.Contracts.type;
import static com.contractguard.domain.analysis.Contracts.withParameters;
import static com.contractguard.domain.analysis.Contracts.withRequest;
import static com.contractguard.domain.analysis.Contracts.withResponse;
import static com.contractguard.domain.analysis.Contracts.withResponses;
import static com.contractguard.domain.analysis.Contracts.withSecurity;
import static com.contractguard.domain.analysis.Severity.BREAKING;
import static com.contractguard.domain.analysis.Severity.COMPATIBLE;
import static com.contractguard.domain.analysis.Severity.WARNING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.contractguard.domain.analysis.rules.DefaultRules;
import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.contract.Parameter;
import com.contractguard.domain.contract.RequestBody;
import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import com.contractguard.domain.contract.SchemaReference;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ContractComparatorTest {

    private final ContractComparator comparator = new ContractComparator(DefaultRules.all());

    // ---------------------------------------------------------------- valores, según la dirección

    static Stream<Arguments> valueChanges() {
        var string = type("string");
        var integer = type("integer");
        var number = type("number");
        return Stream.of(
                //        cambio                    antes    después  regla  en petición  en respuesta
                arguments("tipo distinto", string, integer, "type", BREAKING, BREAKING),
                arguments("integer a number", integer, number, "type", COMPATIBLE, BREAKING),
                arguments("number a integer", number, integer, "type", BREAKING, COMPATIBLE),
                arguments("tipo sin declarar", string, Schema.ANY, "type", COMPATIBLE, BREAKING),
                arguments("tipo declarado", Schema.ANY, string, "type", BREAKING, COMPATIBLE),
                arguments("int32 a int64", format("integer", "int32"), format("integer", "int64"), "format",
                        COMPATIBLE, BREAKING),
                arguments("formato añadido", string, format("string", "date"), "format", BREAKING, COMPATIBLE),
                arguments("formato distinto", format("string", "date"), format("string", "uuid"), "format",
                        BREAKING, BREAKING),
                arguments("pasa a admitir nulos", string, nullable("string"), "nullability", COMPATIBLE, BREAKING),
                arguments("deja de admitir nulos", nullable("string"), string, "nullability", BREAKING, COMPATIBLE),
                arguments("valor eliminado", values("A", "B"), values("A"), "enum-removed", BREAKING, COMPATIBLE),
                arguments("valor añadido", values("A"), values("A", "B"), "enum-added", COMPATIBLE, WARNING),
                arguments("enumeración nueva", string, values("A"), "enum-removed", BREAKING, COMPATIBLE),
                arguments("enumeración retirada", values("A"), string, "enum-added", COMPATIBLE, WARNING),
                arguments("restricción distinta", string, Schema.builder().type("string").constraint("maxLength", "5")
                        .build(), "constraints", WARNING, WARNING),
                arguments("alternativas distintas", Schema.builder().oneOf(List.of(string, integer)).build(),
                        Schema.builder().oneOf(List.of(string, number)).build(), "alternatives", WARNING, WARNING),
                arguments("tipo sustituido por alternativas", string,
                        Schema.builder().anyOf(List.of(string, integer)).build(), "alternatives", WARNING, WARNING));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("valueChanges")
    void classifiesValueChangesByDirection(
            String name, Schema before, Schema after, String rule, Severity inRequest, Severity inResponse) {
        assertThat(compare(withRequest(object(Map.of("value", before))), withRequest(object(Map.of("value", after)))))
                .extracting(Change::rule, Change::severity, change -> change.element().location())
                .containsExactly(tuple(rule, inRequest, "request.value"));
        assertThat(compare(withResponse(object(Map.of("value", before))), withResponse(object(Map.of("value", after)))))
                .extracting(Change::rule, Change::severity, change -> change.element().location())
                .containsExactly(tuple(rule, inResponse, "response.value"));
        assertThat(compare(withParameters(query("value", false, before)), withParameters(query("value", false, after))))
                .extracting(Change::rule, Change::severity, change -> change.element().location())
                .containsExactly(tuple(rule, inRequest, "parameter.query.value"));
    }

    @Test
    void showsThePreviousAndTheNewConstraint() {
        var before = Schema.builder().type("string").constraint("maxLength", "10").build();
        var after = Schema.builder().type("string").constraint("maxLength", "5").build();

        assertThat(compare(withRequest(object(Map.of("value", before))), withRequest(object(Map.of("value", after)))))
                .singleElement().satisfies(change -> {
                    assertThat(change.severity()).isEqualTo(WARNING);
                    assertThat(change.previous()).contains("maxLength", "10");
                    assertThat(change.current()).contains("maxLength", "5");
                });
    }

    // ---------------------------------------------------------------- campos

    static Stream<Arguments> fieldChanges() {
        var string = type("string");
        var none = object(Map.of());
        var optional = object(Map.of("value", string));
        var required = object(Map.of("value", string), "value");
        return Stream.of(
                arguments("opcional nuevo", none, optional, "field-presence", COMPATIBLE, COMPATIBLE),
                arguments("obligatorio nuevo", none, required, "field-presence", BREAKING, COMPATIBLE),
                arguments("opcional eliminado", optional, none, "field-presence", WARNING, BREAKING),
                arguments("obligatorio eliminado", required, none, "field-presence", WARNING, BREAKING),
                arguments("pasa a obligatorio", optional, required, "field-required", BREAKING, COMPATIBLE),
                arguments("pasa a opcional", required, optional, "field-required", COMPATIBLE, BREAKING));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("fieldChanges")
    void classifiesFieldChangesByDirection(
            String name, Schema before, Schema after, String rule, Severity inRequest, Severity inResponse) {
        assertThat(compare(withRequest(before), withRequest(after)))
                .extracting(Change::rule, Change::severity).containsExactly(tuple(rule, inRequest));
        assertThat(compare(withResponse(before), withResponse(after)))
                .extracting(Change::rule, Change::severity).containsExactly(tuple(rule, inResponse));
    }

    @Test
    void ignoresReadOnlyFieldsInRequestsAndWriteOnlyFieldsInResponses() {
        var readOnly = object(Map.of("id", type("string").toBuilder().readOnly(true).build()), "id");
        var writeOnly = object(Map.of("password", type("string").toBuilder().writeOnly(true).build()), "password");

        assertThat(compare(withRequest(object(Map.of())), withRequest(readOnly))).isEmpty();
        assertThat(compare(withResponse(writeOnly), withResponse(object(Map.of())))).isEmpty();
    }

    @Test
    void locatesChangesInsideListsAndMaps() {
        var before = object(Map.of(
                "items", Schema.builder().type("array").items(object(Map.of("sku", type("string")))).build(),
                "totals", Schema.builder().type("object").additionalProperties(type("integer")).build()));
        var after = object(Map.of(
                "items", Schema.builder().type("array").items(object(Map.of())).build(),
                "totals", Schema.builder().type("object").additionalProperties(type("string")).build()));

        assertThat(compare(withResponse(before), withResponse(after)))
                .extracting(change -> change.element().location())
                .containsExactly("response.items[].sku", "response.totals{}");
    }

    // ---------------------------------------------------------------- operaciones

    @Test
    void reportsRemovedOperationOnceAndAddedOperationAsCompatible() {
        var responses = Map.of("200", Map.<String, SchemaNode>of(JSON, object(Map.of("a", type("string")))));
        var before = contract(Map.of(), operation("/old", List.of(), null, responses));
        var after = contract(Map.of(), operation("/new", List.of(), null, responses));

        assertThat(compare(before, after))
                .extracting(Change::rule, Change::severity, Change::previous, Change::current)
                .containsExactly(
                        tuple("operation-presence", COMPATIBLE, null, "POST /new"),
                        tuple("operation-presence", BREAKING, "POST /old", null));
    }

    @Test
    void renamingAPathParameterIsNotAChange() {
        var before = contract(Map.of(), operation("/orders/{id}",
                List.of(new Parameter(Parameter.Location.PATH, "0", "id", true, type("string"))), null, Map.of()));
        var after = contract(Map.of(), operation("/orders/{orderId}",
                List.of(new Parameter(Parameter.Location.PATH, "0", "orderId", true, type("string"))), null, Map.of()));

        assertThat(compare(before, after)).isEmpty();
    }

    @Test
    void classifiesDeprecation() {
        var active = operation("/orders", List.of(), null, Map.of());
        var deprecated = new Operation(active.key(), active.path(), true, List.of(), null, Map.of(), Set.of());

        assertThat(compare(contract(Map.of(), active), contract(Map.of(), deprecated)))
                .extracting(Change::rule, Change::severity).containsExactly(tuple("operation-deprecation", WARNING));
        assertThat(compare(contract(Map.of(), deprecated), contract(Map.of(), active)))
                .extracting(Change::severity).containsExactly(COMPATIBLE);
    }

    static Stream<Arguments> securityChanges() {
        Set<Set<String>> anonymous = Set.of();
        Set<Set<String>> key = Set.of(Set.of("apiKey"));
        Set<Set<String>> keyOrToken = Set.of(Set.of("apiKey"), Set.of("token"));
        Set<Set<String>> keyAndToken = Set.of(Set.of("apiKey", "token"));
        return Stream.of(
                arguments("autenticación nueva", anonymous, key, BREAKING),
                arguments("credencial adicional", key, keyAndToken, BREAKING),
                arguments("alternativa retirada", keyOrToken, key, BREAKING),
                arguments("alternativa nueva", key, keyOrToken, COMPATIBLE),
                arguments("autenticación retirada", key, anonymous, COMPATIBLE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("securityChanges")
    void classifiesSecurityChanges(
            String name, Set<Set<String>> before, Set<Set<String>> after, Severity expected) {
        assertThat(compare(withSecurity(before), withSecurity(after)))
                .extracting(Change::rule, Change::severity).containsExactly(tuple("operation-security", expected));
    }

    @Test
    void classifiesParameterChanges() {
        var none = withParameters();
        var optional = withParameters(query("limit", false, type("integer")));
        var required = withParameters(query("limit", true, type("integer")));

        assertThat(severities(none, required)).containsExactly(BREAKING);
        assertThat(severities(none, optional)).containsExactly(COMPATIBLE);
        assertThat(severities(optional, required)).containsExactly(BREAKING);
        assertThat(severities(required, optional)).containsExactly(COMPATIBLE);
        assertThat(severities(optional, none)).containsExactly(WARNING);
        assertThat(severities(required, none)).containsExactly(WARNING);
    }

    @Test
    void classifiesRequestBodyChanges() {
        var none = withBody(null);
        var optional = withBody(new RequestBody(false, Map.of(JSON, type("string"))));
        var required = withBody(new RequestBody(true, Map.of(JSON, type("string"))));

        assertThat(severities(none, required)).containsExactly(BREAKING);
        assertThat(severities(none, optional)).containsExactly(COMPATIBLE);
        assertThat(severities(optional, required)).containsExactly(BREAKING);
        assertThat(severities(required, optional)).containsExactly(COMPATIBLE);
        assertThat(severities(required, none)).containsExactly(WARNING);
    }

    @Test
    void classifiesResponseAndMediaTypeChanges() {
        Map<String, SchemaNode> json = Map.of(JSON, type("string"));
        Map<String, SchemaNode> xml = Map.of("application/xml", type("string"));

        assertThat(compare(withResponses(Map.of("200", json, "201", json)), withResponses(Map.of("200", json))))
                .extracting(Change::rule, Change::severity).containsExactly(tuple("success-response", BREAKING));
        assertThat(compare(withResponses(Map.of("200", json)), withResponses(Map.of("200", xml))))
                .extracting(Change::rule, Change::severity)
                .containsExactly(tuple("media-type", COMPATIBLE), tuple("media-type", BREAKING));
    }

    @Test
    void reportsErrorResponseChangesForReview() {
        Map<String, SchemaNode> ok = Map.of();
        var before = withResponses(Map.of("200", ok, "404", Map.of(JSON, type("string"))));
        var changed = withResponses(Map.of("200", ok, "404", Map.of(JSON, type("integer"))));
        var removed = withResponses(Map.of("200", ok));

        assertThat(compare(before, changed)).extracting(Change::rule, Change::severity)
                .containsExactly(tuple("error-response", WARNING));
        assertThat(severities(before, removed)).containsExactly(WARNING);
        assertThat(severities(removed, before)).containsExactly(COMPATIBLE);
    }

    @Test
    void treatsDefaultAsSuccessWhenThereIsNoOther() {
        var before = withResponses(Map.of("default", Map.of(JSON, object(Map.of("a", type("string"))))));
        var after = withResponses(Map.of("default", Map.of(JSON, object(Map.of()))));

        assertThat(compare(before, after)).extracting(Change::rule, Change::severity)
                .containsExactly(tuple("field-presence", BREAKING));
    }

    // ---------------------------------------------------------------- composición y referencias

    @Test
    void combinesAllOfBeforeComparing() {
        var name = object(Map.of("name", type("string")), "name");
        var email = object(Map.of("email", type("string")));
        var composed = Schema.builder().allOf(List.of(new SchemaReference("Name"), email)).build();
        var flat = object(Map.of("name", type("string"), "email", type("string")), "name");

        assertThat(compare(withResponse(composed, Map.of("Name", name)), withResponse(flat))).isEmpty();
        assertThat(compare(withResponse(composed, Map.of("Name", name)), withResponse(email)))
                .extracting(change -> change.element().location()).containsExactly("response.name");
    }

    @Test
    void detectsChangesInsideAReferencedAlternative() {
        var union = Schema.builder().oneOf(List.of(new SchemaReference("Card"))).build();

        assertThat(compare(
                withResponse(union, Map.of("Card", object(Map.of("number", type("string"))))),
                withResponse(union, Map.of("Card", object(Map.of())))))
                .extracting(Change::rule, Change::severity).containsExactly(tuple("alternatives", WARNING));
    }

    @Test
    void renamingASharedSchemaIsNotAChange() {
        var customer = object(Map.of("name", type("string")));

        assertThat(compare(
                withResponse(new SchemaReference("Customer"), Map.of("Customer", customer)),
                withResponse(new SchemaReference("Client"), Map.of("Client", customer)))).isEmpty();
    }

    @Test
    void reportsRecursiveSchemaChangesOnceAndRecordsTheEquivalentLocation() {
        var children = Schema.builder().type("array").items(new SchemaReference("Category")).build();
        var before = object(Map.of("name", type("string"), "children", children));
        var after = object(Map.of("children", children));
        var category = new SchemaReference("Category");

        var result = comparator.compare(
                withResponse(category, Map.of("Category", before)), withResponse(category, Map.of("Category", after)));

        assertThat(result.changes()).extracting(change -> change.element().location())
                .containsExactly("response.name");
        assertThat(result.recursiveLocations())
                .extracting(found -> found.repeated().location(), found -> found.equivalentTo().location())
                .containsExactly(tuple("response.children[]", "response"));
    }

    @Test
    void stopsWithAClearErrorWhenSchemasAreTooEntangled() {
        // Cada esquema referencia a todos: los caminos posibles crecen de forma factorial.
        var before = entangled("string");
        var after = entangled("integer");

        Assertions.assertTimeoutPreemptively(Duration.ofSeconds(20), () -> assertThatThrownBy(
                () -> comparator.compare(before, after)).isInstanceOf(ContractTooComplexException.class));
        assertThat(compare(before, entangled("string"))).isEmpty();
    }

    // ---------------------------------------------------------------- renombrados y determinismo

    @Test
    void suggestsRenamesWithoutChangingSeverity() {
        var before = object(Map.of("customerId", type("string"), "total", type("number")));
        var after = object(Map.of("id", type("integer"), "currency", type("string")));

        var result = comparator.compare(withResponse(before), withResponse(after));

        assertThat(result.possibleRenames())
                .extracting(rename -> rename.from().location(), rename -> rename.to().location(),
                        PossibleRename::typeChanged)
                .containsExactly(tuple("response.customerId", "response.id", true));
        assertThat(result.changes()).filteredOn(change -> change.element().location().equals("response.customerId"))
                .extracting(Change::severity).containsExactly(BREAKING);
        assertThat(result.worstSeverity()).isEqualTo(BREAKING);
    }

    @Test
    void recognizesRenamesIgnoringCaseAndSeparators() {
        assertThat(PossibleRename.isLikely("first_name", "firstName")).isTrue();
        assertThat(PossibleRename.isLikely("id", "customer-id")).isTrue();
        assertThat(PossibleRename.isLikely("email", "phone")).isFalse();
    }

    @Test
    void producesTheSameResultRegardlessOfDeclarationOrder() {
        var first = operation("/a", List.of(), null, Map.of());
        var second = operation("/b", List.of(), null, Map.of());
        var empty = contract(Map.of());

        assertThat(comparator.compare(contract(Map.of(), first, second), empty))
                .isEqualTo(comparator.compare(contract(Map.of(), second, first), empty));
    }

    @Test
    void rejectsRulesWithTheSameIdentifier() {
        var rule = DefaultRules.all().get(0);
        assertThatThrownBy(() -> new ContractComparator(List.of(rule, rule)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalizesPathParameterNames() {
        assertThat(OperationKey.of(HttpMethod.GET, "/a/{id}/b/{other}").normalizedPath()).isEqualTo("/a/{}/b/{}");
    }

    // ---------------------------------------------------------------- utilidades

    private List<Change> compare(ApiContract before, ApiContract after) {
        return comparator.compare(before, after).changes();
    }

    private List<Severity> severities(ApiContract before, ApiContract after) {
        return compare(before, after).stream().map(Change::severity).toList();
    }

    private static ApiContract withBody(RequestBody body) {
        return contract(Map.of(), operation("/orders", List.of(), body, Map.of()));
    }

    private static Parameter query(String name, boolean required, Schema schema) {
        return new Parameter(Parameter.Location.QUERY, name, name, required, schema);
    }

    private static Schema format(String type, String format) {
        return Schema.builder().type(type).format(format).build();
    }

    private static Schema nullable(String type) {
        return Schema.builder().type(type).nullable(true).build();
    }

    private static Schema values(String... values) {
        return Schema.builder().type("string").enumValues(List.of(values)).build();
    }

    private static ApiContract entangled(String leafType) {
        var shared = new HashMap<String, SchemaNode>();
        for (int i = 0; i < 15; i++) {
            var properties = new HashMap<String, SchemaNode>();
            properties.put("leaf", type(leafType));
            for (int j = 0; j < 15; j++) {
                properties.put("p" + j, new SchemaReference("S" + j));
            }
            shared.put("S" + i, object(properties));
        }
        return withResponse(new SchemaReference("S0"), shared);
    }
}
