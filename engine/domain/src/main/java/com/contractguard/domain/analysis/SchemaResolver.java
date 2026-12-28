package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import com.contractguard.domain.contract.SchemaReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Sustituye referencias y combina {@code allOf} en un único esquema. */
final class SchemaResolver {

    private static final int MAX_DEPTH = 200;
    private static final int MAX_STEPS = 200_000;

    private final Map<String, SchemaNode> components;
    private final Map<SchemaNode, Schema> resolved = new HashMap<>();
    private int steps;

    SchemaResolver(Map<String, SchemaNode> components) {
        this.components = components;
    }

    Schema resolve(SchemaNode node) {
        var known = resolved.get(node);
        if (known == null) {
            known = resolve(node, new HashSet<>(), 0);
            resolved.put(node, known);
        }
        return known;
    }

    private Schema resolve(SchemaNode node, Set<String> active, int depth) {
        if (depth > MAX_DEPTH || ++steps > MAX_STEPS) {
            throw new ContractTooComplexException();
        }
        if (node instanceof SchemaReference reference) {
            return resolveReference(reference.name(), active, depth);
        }
        var schema = (Schema) node;
        if (schema.allOf().isEmpty()) {
            return schema;
        }
        var parts = schema.allOf().stream().map(part -> resolve(part, active, depth + 1)).toList();
        var merged = schema.toBuilder().allOf(List.of()).build();
        for (var part : parts) {
            merged = merge(merged, part);
        }
        // "nullable" junto a un allOf sin tipo propio se usa en la práctica para admitir nulos.
        var nullable = schema.nullable()
                || schema.types().isEmpty() && parts.stream().allMatch(Schema::nullable);
        return merged.toBuilder().nullable(nullable).build();
    }

    private Schema resolveReference(String name, Set<String> active, int depth) {
        if (!active.add(name)) {
            return Schema.ANY; // allOf que se incluye a sí mismo: no aporta ninguna restricción
        }
        try {
            var target = components.get(name);
            if (target == null) {
                throw new IllegalArgumentException("Esquema no definido: " + name);
            }
            return resolve(target, active, depth + 1);
        } finally {
            active.remove(name);
        }
    }

    private static Schema merge(Schema a, Schema b) {
        var merged = a.toBuilder()
                .types(mergeTypes(a.types(), b.types()))
                .format(a.format() != null ? a.format() : b.format())
                .enumValues(narrow(a.enumValues(), b.enumValues()))
                .required(b.required())
                .items(both(a.items(), b.items()))
                .additionalProperties(both(a.additionalProperties(), b.additionalProperties()))
                .oneOf(union(a.oneOf(), b.oneOf()))
                .anyOf(union(a.anyOf(), b.anyOf()))
                .not(neither(a.not(), b.not()))
                .discriminator(a.discriminator() != null ? a.discriminator() : b.discriminator())
                .readOnly(a.readOnly() || b.readOnly())
                .writeOnly(a.writeOnly() || b.writeOnly());
        b.properties().forEach((name, schema) -> merged.property(name, both(a.properties().get(name), schema)));
        b.constraints().forEach((name, value) -> {
            var existing = a.constraints().get(name);
            merged.constraint(name, existing == null || existing.equals(value) ? value : existing + " y " + value);
        });
        return merged.build();
    }

    private static Set<String> mergeTypes(Set<String> a, Set<String> b) {
        if (a.contains("number") && b.contains("integer") && !a.contains("integer")) {
            return b;
        }
        if (b.contains("number") && a.contains("integer") && !b.contains("integer")) {
            return a;
        }
        return narrow(a, b);
    }

    private static Set<String> narrow(Set<String> a, Set<String> b) {
        if (a.isEmpty()) {
            return b;
        }
        var common = new TreeSet<>(a);
        common.retainAll(b);
        return b.isEmpty() || common.isEmpty() ? a : common;
    }

    private static Set<SchemaNode> union(Set<SchemaNode> a, Set<SchemaNode> b) {
        var all = new java.util.LinkedHashSet<>(a);
        all.addAll(b);
        return all;
    }

    private static SchemaNode both(SchemaNode a, SchemaNode b) {
        if (a == null || a.equals(b)) {
            return b;
        }
        return b == null ? a : Schema.builder().allOf(List.of(a, b)).build();
    }

    private static SchemaNode neither(SchemaNode a, SchemaNode b) {
        if (a == null || a.equals(b)) {
            return b;
        }
        return b == null ? a : Schema.builder().anyOf(List.of(a, b)).build();
    }
}
