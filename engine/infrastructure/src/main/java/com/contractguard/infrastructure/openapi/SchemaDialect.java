package com.contractguard.infrastructure.openapi;

import io.swagger.v3.oas.models.media.Schema;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Diferencias entre versiones de OpenAPI al declarar tipos y nulos. */
enum SchemaDialect {

    OPENAPI_3_0 {
        @Override
        Set<String> declaredTypes(Schema<?> schema) {
            return schema.getType() == null ? Set.of() : Set.of(schema.getType());
        }

        @Override
        boolean isNullable(Schema<?> schema) {
            return Boolean.TRUE.equals(schema.getNullable());
        }
    },

    OPENAPI_3_1 {
        @Override
        Set<String> declaredTypes(Schema<?> schema) {
            Collection<String> types = schema.getTypes() == null ? Set.of() : schema.getTypes();
            var withoutNull = new TreeSet<>(types);
            withoutNull.remove("null");
            return withoutNull;
        }

        @Override
        boolean isNullable(Schema<?> schema) {
            return schema.getTypes() != null && schema.getTypes().contains("null");
        }
    };

    abstract Set<String> declaredTypes(Schema<?> schema);

    abstract boolean isNullable(Schema<?> schema);

    boolean isOnlyNull(Schema<?> schema) {
        return isNullable(schema) && declaredTypes(schema).isEmpty() && this == OPENAPI_3_1;
    }

    static Optional<SchemaDialect> forVersion(String version) {
        if (version.matches("3\\.0\\.\\d+")) {
            return Optional.of(OPENAPI_3_0);
        }
        return version.matches("3\\.1\\.\\d+") ? Optional.of(OPENAPI_3_1) : Optional.empty();
    }
}
