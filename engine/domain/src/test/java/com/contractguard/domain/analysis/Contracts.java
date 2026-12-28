package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.contract.Parameter;
import com.contractguard.domain.contract.RequestBody;
import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Contratos mínimos para probar las reglas. */
final class Contracts {

    static final String JSON = "application/json";

    private Contracts() {
    }

    static Schema type(String name) {
        return Schema.builder().type(name).build();
    }

    static Schema object(Map<String, SchemaNode> properties, String... required) {
        var builder = Schema.builder().type("object").required(List.of(required));
        properties.forEach(builder::property);
        return builder.build();
    }

    static ApiContract withResponse(SchemaNode schema) {
        return withResponse(schema, Map.of());
    }

    static ApiContract withResponse(SchemaNode schema, Map<String, SchemaNode> shared) {
        return contract(shared, operation("/orders", List.of(), null, Map.of("200", Map.of(JSON, schema))));
    }

    static ApiContract withRequest(SchemaNode schema) {
        return contract(Map.of(), operation("/orders", List.of(),
                new RequestBody(true, Map.of(JSON, schema)), Map.of("200", Map.of())));
    }

    static ApiContract withParameters(Parameter... parameters) {
        return contract(Map.of(), operation("/orders", List.of(parameters), null, Map.of("200", Map.of())));
    }

    static ApiContract withResponses(Map<String, Map<String, SchemaNode>> responses) {
        return contract(Map.of(), operation("/orders", List.of(), null, responses));
    }

    static ApiContract withSecurity(Set<Set<String>> security) {
        return contract(Map.of(), new Operation(OperationKey.of(HttpMethod.POST, "/orders"), "/orders", false,
                List.of(), null, Map.of("200", Map.of()), security));
    }

    static ApiContract contract(Map<String, SchemaNode> shared, Operation... operations) {
        return ApiContract.of("1.0.0", List.of(operations), shared);
    }

    static Operation operation(String path, List<Parameter> parameters, RequestBody body,
                               Map<String, Map<String, SchemaNode>> responses) {
        return new Operation(
                OperationKey.of(HttpMethod.POST, path), path, false, parameters, body, responses, Set.of());
    }
}
