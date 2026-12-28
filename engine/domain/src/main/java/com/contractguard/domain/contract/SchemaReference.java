package com.contractguard.domain.contract;

import java.util.Objects;

public record SchemaReference(String name) implements SchemaNode {

    public SchemaReference {
        Objects.requireNonNull(name);
    }
}
