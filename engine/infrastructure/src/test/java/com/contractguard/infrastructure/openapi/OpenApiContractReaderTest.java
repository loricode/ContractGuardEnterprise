package com.contractguard.infrastructure.openapi;

import static com.contractguard.domain.analysis.Severity.BREAKING;
import static com.contractguard.domain.analysis.Severity.COMPATIBLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.contractguard.application.contract.InvalidContractException;
import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.ContractComparator;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.rules.DefaultRules;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OpenApiContractReaderTest {

    private final OpenApiContractReader reader = new OpenApiContractReader();
    private final ContractComparator comparator = new ContractComparator(DefaultRules.all());

    @Test
    void detectsTheRenamedIdentifierAndTheRemovedEmail() {
        var result = compare(resource("customer-v1.yaml"), resource("customer-v2.yaml"));

        assertThat(result.changes())
                .extracting(change -> change.element().location(), Change::severity, Change::previous, Change::current)
                .containsExactly(
                        tuple("response.customerId", BREAKING, "string", null),
                        tuple("response.email", BREAKING, "string", null),
                        tuple("response.id", COMPATIBLE, null, "integer"));
        assertThat(result.possibleRenames()).singleElement().satisfies(rename -> {
            assertThat(rename.from().location()).isEqualTo("response.customerId");
            assertThat(rename.to().location()).isEqualTo("response.id");
            assertThat(rename.typeChanged()).isTrue();
        });
        assertThat(result).isEqualTo(compare(resource("customer-v1.yaml"), resource("customer-v2.yaml")));
    }

    @Test
    void ignoresFormatKeyOrderDescriptionsAndPathParameterNames() {
        assertThat(compare(resource("customer-v1.yaml"), resource("customer-v1-reordered.json")).changes()).isEmpty();
    }

    @Test
    void understandsBothWaysOfDeclaringNullsAcrossVersions() {
        var v30 = schemaContract("3.0.3", "{type: string, nullable: true}");

        assertThat(compare(v30, schemaContract("3.1.0", "{type: [string, 'null']}")).changes()).isEmpty();
        assertThat(compare(v30, schemaContract("3.1.0", "{anyOf: [{type: string}, {type: 'null'}]}")).changes())
                .isEmpty();
        assertThat(compare(schemaContract("3.1.0", "{type: string}"), v30).changes())
                .extracting(Change::rule, Change::severity).containsExactly(tuple("nullability", BREAKING));
    }

    @Test
    void readsPropertiesNextToAReferenceOnlyInOpenApi31() {
        var plain = "{$ref: '#/components/schemas/Text'}";
        var extended = "{$ref: '#/components/schemas/Text', maxLength: 5}";

        assertThat(compare(schemaContract("3.0.3", plain), schemaContract("3.0.3", extended)).changes()).isEmpty();
        assertThat(compare(schemaContract("3.1.0", plain), schemaContract("3.1.0", extended)).changes())
                .extracting(Change::rule).containsExactly("constraints");
    }

    @Test
    void readsSharedParametersBodiesResponsesAndSecurity() {
        var contract = reader.read("""
                openapi: 3.0.3
                info: {title: t, version: '1'}
                security: [{key: []}]
                paths:
                  /orders:
                    parameters: [{$ref: '#/components/parameters/Trace'}]
                    post:
                      requestBody: {$ref: '#/components/requestBodies/Order'}
                      responses: {'201': {$ref: '#/components/responses/Created'}}
                components:
                  parameters:
                    Trace: {name: X-Trace, in: header, required: true, schema: {type: string}}
                  requestBodies:
                    Order: {required: true, content: {application/json: {schema: {type: object}}}}
                  responses:
                    Created: {description: ok, content: {application/json: {schema: {type: string}}}}
                  securitySchemes:
                    key: {type: apiKey, in: header, name: X-Key}
                """);

        assertThat(contract.operations().values()).singleElement().satisfies(operation -> {
            assertThat(operation.parameters()).extracting("name", "required").containsExactly(tuple("X-Trace", true));
            assertThat(operation.requestBody().required()).isTrue();
            assertThat(operation.responses().get("201")).containsKey("application/json");
            assertThat(operation.security()).hasSize(1);
        });
    }

    @Test
    void rejectsExternalReferencesWithoutRequestingThem() throws IOException {
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            var url = "http://localhost:" + server.getAddress().getPort() + "/schema.yaml";
            assertThat(errors(schemaContract("3.0.3", "{$ref: '" + url + "'}")))
                    .containsExactly("Referencia externa no admitida: " + url);
            assertThat(errors(schemaContract("3.0.3", "{$ref: './otro.yaml#/Schema'}")))
                    .singleElement().asString().contains("externa");
            assertThat(requests).hasValue(0);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsUnresolvedReferences() {
        assertThat(errors(schemaContract("3.0.3", "{$ref: '#/components/schemas/Missing'}")))
                .singleElement().asString().contains("no existe");
        assertThat(errors(schemaContract("3.0.3", "{$ref: '#/paths/x'}")))
                .singleElement().asString().contains("no admitida");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "hola", "[]", "{", "a: [", "openapi: 3.0.3", "swagger: '2.0'", "openapi: 4.0.0"})
    void rejectsDocumentsThatAreNotSupportedContracts(String source) {
        assertThat(errors(source)).isNotEmpty();
    }

    @Test
    void rejectsContractsOverOneMegabyte() {
        var valid = resource("customer-v1.yaml");
        var atLimit = valid + "#".repeat(OpenApiContractReader.MAX_BYTES - valid.length());

        assertThat(reader.read(atLimit).operations()).hasSize(1);
        assertThat(errors(atLimit + "#")).singleElement().asString().contains("1 MB");
    }

    private ContractComparison compare(String before, String after) {
        return comparator.compare(reader.read(before), reader.read(after));
    }

    private List<String> errors(String source) {
        return catchThrowableOfType(InvalidContractException.class, () -> reader.read(source)).errors();
    }

    private static String schemaContract(String version, String schema) {
        return """
                openapi: %s
                info: {title: t, version: '1'}
                paths:
                  /values:
                    get:
                      responses:
                        '200':
                          description: ok
                          content:
                            application/json:
                              schema: %s
                components:
                  schemas:
                    Text: {type: string}
                """.formatted(version, schema);
    }

    private static String resource(String name) {
        try (var stream = OpenApiContractReaderTest.class.getResourceAsStream("/contracts/" + name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
