package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.OperationKey;

/**
 * Lugar del contrato que se compara.
 *
 * @param location por ejemplo {@code response.items[].sku} o {@code parameter.query.limit}
 */
public record Element(OperationKey operation, String path, Scope scope, String location) {

    Element at(Scope newScope, String newLocation) {
        return new Element(operation, path, newScope, newLocation);
    }

    Element property(String name) {
        return at(scope, location + "." + name);
    }

    Element items() {
        return at(scope, location + "[]");
    }

    Element mapValues() {
        return at(scope, location + "{}");
    }
}
