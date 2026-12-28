package com.contractguard.infrastructure.openapi;

import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import com.contractguard.domain.contract.SchemaReference;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Convierte esquemas de swagger-parser al modelo del dominio. */
final class SchemaMapper {

    private final SchemaDialect dialect;

    SchemaMapper(SchemaDialect dialect) {
        this.dialect = dialect;
    }

    SchemaNode map(io.swagger.v3.oas.models.media.Schema<?> source) {
        if (source == null || Boolean.TRUE.equals(source.getBooleanSchemaValue())) {
            return Schema.ANY;
        }
        if (Boolean.FALSE.equals(source.getBooleanSchemaValue())) {
            return Schema.builder().not(Schema.ANY).build();
        }
        var own = mapOwn(source);
        if (source.get$ref() == null) {
            return own;
        }
        var reference = new SchemaReference(OpenApiReferences.componentName(source.get$ref()));
        // OpenAPI 3.1 admite más propiedades junto a $ref; en 3.0 se ignoran.
        return dialect == SchemaDialect.OPENAPI_3_0 || own.equals(Schema.ANY)
                ? reference
                : own.toBuilder().allOf(List.of(reference)).build();
    }

    private Schema mapOwn(io.swagger.v3.oas.models.media.Schema<?> source) {
        var target = Schema.builder()
                .types(types(source))
                .format(source.getFormat())
                .nullable(dialect.isNullable(source))
                .enumValues(enumValues(source))
                .items(source.getItems() == null ? null : map(source.getItems()))
                .allOf(mapAll(source.getAllOf()))
                .not(source.getNot() == null ? null : map(source.getNot()))
                .readOnly(Boolean.TRUE.equals(source.getReadOnly()))
                .writeOnly(Boolean.TRUE.equals(source.getWriteOnly()));
        if (source.getProperties() != null) {
            source.getProperties().forEach((name, schema) -> target.property(name, map(schema)));
        }
        if (source.getRequired() != null) {
            target.required(source.getRequired());
        }
        mapAdditionalProperties(source, target);
        mapAlternatives(source, target);
        constraints(source).forEach(target::constraint);
        return target.build();
    }

    /** Un esquema con campos o elementos pero sin tipo es, en la práctica, un objeto o una lista. */
    private Set<String> types(io.swagger.v3.oas.models.media.Schema<?> source) {
        var declared = dialect.declaredTypes(source);
        if (!declared.isEmpty()) {
            return declared;
        }
        if (source.getProperties() != null && !source.getProperties().isEmpty()) {
            return Set.of("object");
        }
        return source.getItems() != null ? Set.of("array") : Set.of();
    }

    private static List<String> enumValues(io.swagger.v3.oas.models.media.Schema<?> source) {
        var values = new ArrayList<Object>();
        if (source.getEnum() != null) {
            values.addAll(source.getEnum());
        }
        if (source.getConst() != null) {
            values.add(source.getConst());
        }
        return values.stream().filter(Objects::nonNull).map(SchemaMapper::text).toList();
    }

    private void mapAdditionalProperties(io.swagger.v3.oas.models.media.Schema<?> source, Schema.Builder target) {
        if (source.getAdditionalProperties() instanceof io.swagger.v3.oas.models.media.Schema<?> values
                && values.getBooleanSchemaValue() == null) {
            target.additionalProperties(map(values));
            target.constraint("additionalProperties", "con esquema");
        } else if (Boolean.FALSE.equals(source.getAdditionalProperties())
                || source.getAdditionalProperties() instanceof io.swagger.v3.oas.models.media.Schema<?> values
                && Boolean.FALSE.equals(values.getBooleanSchemaValue())) {
            target.constraint("additionalProperties", "false");
        }
    }

    private void mapAlternatives(io.swagger.v3.oas.models.media.Schema<?> source, Schema.Builder target) {
        if (source.getDiscriminator() != null) {
            var mapping = source.getDiscriminator().getMapping();
            target.discriminator(source.getDiscriminator().getPropertyName() + " "
                    + (mapping == null ? "" : new TreeMap<>(mapping)));
        }
        var unwrapped = new ArrayList<SchemaNode>();
        target.oneOf(alternatives(source.getOneOf(), target, unwrapped));
        target.anyOf(alternatives(source.getAnyOf(), target, unwrapped));
        if (!unwrapped.isEmpty()) {
            unwrapped.addAll(mapAll(source.getAllOf()));
            target.allOf(unwrapped);
        }
    }

    /** "X o null" es la forma habitual en 3.1 de declarar que X admite nulos, no una alternativa real. */
    private List<SchemaNode> alternatives(List<io.swagger.v3.oas.models.media.Schema> options,
                                          Schema.Builder target, List<SchemaNode> unwrapped) {
        if (options == null) {
            return List.of();
        }
        var withoutNull = options.stream().filter(option -> !dialect.isOnlyNull(option)).toList();
        if (withoutNull.size() < options.size()) {
            target.nullable(true);
            if (withoutNull.size() == 1) {
                unwrapped.add(map(withoutNull.get(0)));
                return List.of();
            }
        }
        return mapAll(withoutNull);
    }

    private List<SchemaNode> mapAll(List<io.swagger.v3.oas.models.media.Schema> schemas) {
        return schemas == null ? List.of() : schemas.stream().map(schema -> map(schema)).toList();
    }

    private static Map<String, String> constraints(io.swagger.v3.oas.models.media.Schema<?> source) {
        var values = new TreeMap<String, Object>();
        put(values, "default", source.getDefault());
        put(values, "pattern", source.getPattern());
        put(values, "minLength", source.getMinLength());
        put(values, "maxLength", source.getMaxLength());
        put(values, "minimum", source.getMinimum());
        put(values, "maximum", source.getMaximum());
        put(values, "exclusiveMinimum",
                source.getExclusiveMinimumValue() != null ? source.getExclusiveMinimumValue() : onlyTrue(source.getExclusiveMinimum()));
        put(values, "exclusiveMaximum",
                source.getExclusiveMaximumValue() != null ? source.getExclusiveMaximumValue() : onlyTrue(source.getExclusiveMaximum()));
        put(values, "multipleOf", source.getMultipleOf());
        put(values, "minItems", source.getMinItems());
        put(values, "maxItems", source.getMaxItems());
        put(values, "uniqueItems", onlyTrue(source.getUniqueItems()));
        put(values, "minProperties", source.getMinProperties());
        put(values, "maxProperties", source.getMaxProperties());
        // Palabras de JSON Schema 2020-12 que no se interpretan: basta con saber si cambiaron.
        put(values, "patternProperties", source.getPatternProperties());
        put(values, "propertyNames", source.getPropertyNames());
        put(values, "prefixItems", source.getPrefixItems());
        put(values, "contains", source.getContains());
        put(values, "minContains", source.getMinContains());
        put(values, "maxContains", source.getMaxContains());
        put(values, "if", source.getIf());
        put(values, "then", source.getThen());
        put(values, "else", source.getElse());
        put(values, "dependentRequired", source.getDependentRequired());
        put(values, "dependentSchemas", source.getDependentSchemas());
        put(values, "unevaluatedProperties", source.getUnevaluatedProperties());
        put(values, "unevaluatedItems", source.getUnevaluatedItems());
        var result = new TreeMap<String, String>();
        values.forEach((name, value) -> result.put(name, text(value)));
        return result;
    }

    private static Boolean onlyTrue(Boolean value) {
        return Boolean.TRUE.equals(value) ? value : null;
    }

    private static void put(Map<String, Object> values, String name, Object value) {
        if (value != null) {
            values.put(name, value);
        }
    }

    private static String text(Object value) {
        return value instanceof BigDecimal number
                ? number.stripTrailingZeros().toPlainString()
                : String.valueOf(value);
    }
}
