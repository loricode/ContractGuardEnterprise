package com.contractguard.domain.contract;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Esquema normalizado. Solo contiene lo que influye en la compatibilidad: descripciones y ejemplos
 * se descartan, por lo que dos esquemas iguales significan lo mismo.
 *
 * @param types       tipos admitidos, sin {@code null}; vacío significa cualquiera
 * @param constraints otras restricciones (longitud, patrón, valor predeterminado...) por nombre
 */
public record Schema(
        Set<String> types,
        String format,
        boolean nullable,
        Set<String> enumValues,
        Map<String, SchemaNode> properties,
        Set<String> required,
        SchemaNode items,
        SchemaNode additionalProperties,
        List<SchemaNode> allOf,
        Set<SchemaNode> oneOf,
        Set<SchemaNode> anyOf,
        SchemaNode not,
        String discriminator,
        Map<String, String> constraints,
        boolean readOnly,
        boolean writeOnly) implements SchemaNode {

    public static final Schema ANY = builder().build();

    public Schema {
        types = sorted(types);
        enumValues = sorted(enumValues);
        properties = Collections.unmodifiableMap(new TreeMap<>(properties));
        required = sorted(required);
        allOf = List.copyOf(allOf);
        oneOf = Collections.unmodifiableSet(new LinkedHashSet<>(oneOf));
        anyOf = Collections.unmodifiableSet(new LinkedHashSet<>(anyOf));
        constraints = Collections.unmodifiableMap(new TreeMap<>(constraints));
    }

    private static Set<String> sorted(Set<String> values) {
        return Collections.unmodifiableSet(new TreeSet<>(values));
    }

    public boolean hasAlternatives() {
        return !oneOf.isEmpty() || !anyOf.isEmpty() || not != null;
    }

    /** Esquemas contenidos directamente en este. */
    public List<SchemaNode> children() {
        var children = new ArrayList<>(properties.values());
        children.addAll(allOf);
        children.addAll(oneOf);
        children.addAll(anyOf);
        for (var child : new SchemaNode[] {items, additionalProperties, not}) {
            if (child != null) {
                children.add(child);
            }
        }
        return children;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        var copy = new Builder();
        copy.types.addAll(types);
        copy.format = format;
        copy.nullable = nullable;
        copy.enumValues.addAll(enumValues);
        copy.properties.putAll(properties);
        copy.required.addAll(required);
        copy.items = items;
        copy.additionalProperties = additionalProperties;
        copy.allOf.addAll(allOf);
        copy.oneOf.addAll(oneOf);
        copy.anyOf.addAll(anyOf);
        copy.not = not;
        copy.discriminator = discriminator;
        copy.constraints.putAll(constraints);
        copy.readOnly = readOnly;
        copy.writeOnly = writeOnly;
        return copy;
    }

    public static final class Builder {
        private final Set<String> types = new TreeSet<>();
        private String format;
        private boolean nullable;
        private final Set<String> enumValues = new TreeSet<>();
        private final Map<String, SchemaNode> properties = new TreeMap<>();
        private final Set<String> required = new TreeSet<>();
        private SchemaNode items;
        private SchemaNode additionalProperties;
        private final List<SchemaNode> allOf = new ArrayList<>();
        private final Set<SchemaNode> oneOf = new LinkedHashSet<>();
        private final Set<SchemaNode> anyOf = new LinkedHashSet<>();
        private SchemaNode not;
        private String discriminator;
        private final Map<String, String> constraints = new TreeMap<>();
        private boolean readOnly;
        private boolean writeOnly;

        public Builder types(Collection<String> values) {
            types.clear();
            types.addAll(values);
            return this;
        }

        public Builder type(String value) {
            return types(Set.of(value));
        }

        public Builder format(String value) {
            format = value;
            return this;
        }

        public Builder nullable(boolean value) {
            nullable = value;
            return this;
        }

        public Builder enumValues(Collection<String> values) {
            enumValues.clear();
            enumValues.addAll(values);
            return this;
        }

        public Builder property(String name, SchemaNode schema) {
            properties.put(name, schema);
            return this;
        }

        public Builder required(Collection<String> names) {
            required.addAll(names);
            return this;
        }

        public Builder items(SchemaNode value) {
            items = value;
            return this;
        }

        public Builder additionalProperties(SchemaNode value) {
            additionalProperties = value;
            return this;
        }

        public Builder allOf(Collection<? extends SchemaNode> values) {
            allOf.clear();
            allOf.addAll(values);
            return this;
        }

        public Builder oneOf(Collection<? extends SchemaNode> values) {
            oneOf.clear();
            oneOf.addAll(values);
            return this;
        }

        public Builder anyOf(Collection<? extends SchemaNode> values) {
            anyOf.clear();
            anyOf.addAll(values);
            return this;
        }

        public Builder not(SchemaNode value) {
            not = value;
            return this;
        }

        public Builder discriminator(String value) {
            discriminator = value;
            return this;
        }

        public Builder constraint(String name, String value) {
            constraints.put(name, value);
            return this;
        }

        public Builder readOnly(boolean value) {
            readOnly = value;
            return this;
        }

        public Builder writeOnly(boolean value) {
            writeOnly = value;
            return this;
        }

        public Schema build() {
            return new Schema(types, format, nullable, enumValues, properties, required, items,
                    additionalProperties, allOf, oneOf, anyOf, not, discriminator, constraints, readOnly, writeOnly);
        }
    }
}
