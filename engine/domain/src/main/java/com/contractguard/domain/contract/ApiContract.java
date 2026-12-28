package com.contractguard.domain.contract;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** Contrato normalizado, independiente del formato y de la versión de OpenAPI. */
public record ApiContract(String version, Map<OperationKey, Operation> operations, Map<String, SchemaNode> schemas) {

    public ApiContract {
        operations = Map.copyOf(operations);
        schemas = Map.copyOf(schemas);
    }

    public static ApiContract of(String version, Collection<Operation> operations, Map<String, SchemaNode> schemas) {
        var byKey = new TreeMap<OperationKey, Operation>();
        operations.forEach(operation -> byKey.put(operation.key(), operation));
        return new ApiContract(version, byKey, schemas);
    }
}
