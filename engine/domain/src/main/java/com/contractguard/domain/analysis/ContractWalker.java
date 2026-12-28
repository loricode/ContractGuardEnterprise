package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.Parameter;
import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/** Recorre dos contratos en paralelo y entrega cada par de elementos. No decide qué es incompatible. */
final class ContractWalker {

    private static final int MAX_DEPTH = 200;
    private static final int MAX_VISITS = 100_000;

    private record NodePair(SchemaNode base, SchemaNode head) {
    }

    private final ApiContract base;
    private final ApiContract head;
    private final SchemaResolver baseSchemas;
    private final SchemaResolver headSchemas;
    private final UnchangedSchemas unchanged;
    private final Consumer<Comparison> visitor;

    private final Map<NodePair, Element> active = new HashMap<>();
    private final Set<PossibleRename> renames = new TreeSet<>();
    private final List<RecursiveLocation> recursiveLocations = new ArrayList<>();
    private int visits;

    ContractWalker(ApiContract base, ApiContract head, Consumer<Comparison> visitor) {
        this.base = base;
        this.head = head;
        this.baseSchemas = new SchemaResolver(base.schemas());
        this.headSchemas = new SchemaResolver(head.schemas());
        this.unchanged = new UnchangedSchemas(base.schemas(), head.schemas());
        this.visitor = visitor;
    }

    void walk() {
        for (var key : union(base.operations().keySet(), head.operations().keySet())) {
            var before = base.operations().get(key);
            var after = head.operations().get(key);
            var path = (before != null ? before : after).path();
            var element = new Element(key, path, Scope.OPERATION, "operation");
            visitor.accept(new Comparison.OfOperation(element, before, after));
            if (before != null && after != null) {
                walkParameters(element, before, after);
                walkRequestBody(element, before, after);
                walkResponses(element, before, after);
            }
        }
    }

    Collection<PossibleRename> renames() {
        return renames;
    }

    List<RecursiveLocation> recursiveLocations() {
        return recursiveLocations;
    }

    private void walkParameters(Element operation, Operation before, Operation after) {
        var baseParameters = byIdentity(before.parameters());
        var headParameters = byIdentity(after.parameters());
        for (var identity : union(baseParameters.keySet(), headParameters.keySet())) {
            var old = baseParameters.get(identity);
            var current = headParameters.get(identity);
            var shown = old != null ? old : current;
            var element = operation.at(Scope.PARAMETER,
                    "parameter." + shown.location().label() + "." + shown.name());
            visitor.accept(new Comparison.OfParameter(element, old, current));
            if (old != null && current != null) {
                walkSchema(element, old.schema(), current.schema());
            }
        }
    }

    private static Map<String, Parameter> byIdentity(List<Parameter> parameters) {
        var result = new TreeMap<String, Parameter>();
        parameters.forEach(parameter -> result.put(parameter.location() + ":" + parameter.key(), parameter));
        return result;
    }

    private void walkRequestBody(Element operation, Operation before, Operation after) {
        var element = operation.at(Scope.REQUEST, "request");
        visitor.accept(new Comparison.OfRequestBody(element, before.requestBody(), after.requestBody()));
        if (before.requestBody() != null && after.requestBody() != null) {
            walkContent(element, before.requestBody().content(), after.requestBody().content());
        }
    }

    private void walkResponses(Element operation, Operation before, Operation after) {
        var element = operation.at(Scope.RESPONSE, "response");
        for (var status : union(before.responses().keySet(), after.responses().keySet())) {
            var old = before.responses().get(status);
            var current = after.responses().get(status);
            var success = old != null ? before.isSuccess(status) : after.isSuccess(status);
            visitor.accept(new Comparison.OfResponse(element, status, success, old != null, current != null,
                    old != null && current != null && !sameContent(old, current)));
            if (success && old != null && current != null) {
                walkContent(element, old, current);
            }
        }
    }

    private boolean sameContent(Map<String, SchemaNode> before, Map<String, SchemaNode> after) {
        return before.keySet().equals(after.keySet())
                && before.keySet().stream().allMatch(type -> unchanged.areSame(before.get(type), after.get(type)));
    }

    private void walkContent(Element element, Map<String, SchemaNode> before, Map<String, SchemaNode> after) {
        for (var mediaType : union(before.keySet(), after.keySet())) {
            var inBase = before.containsKey(mediaType);
            var inHead = after.containsKey(mediaType);
            visitor.accept(new Comparison.OfMediaType(element, mediaType, inBase, inHead));
            if (inBase && inHead) {
                walkSchema(element, before.get(mediaType), after.get(mediaType));
            }
        }
    }

    private void walkSchema(Element element, SchemaNode before, SchemaNode after) {
        if (unchanged.areSame(before, after)) {
            return;
        }
        var pair = new NodePair(before, after);
        var ancestor = active.get(pair);
        if (ancestor != null) {
            recursiveLocations.add(new RecursiveLocation(element, ancestor));
            return;
        }
        if (active.size() >= MAX_DEPTH || ++visits > MAX_VISITS) {
            throw new ContractTooComplexException();
        }
        active.put(pair, element);
        try {
            compareResolved(element, baseSchemas.resolve(before), headSchemas.resolve(after));
        } finally {
            active.remove(pair);
        }
    }

    private void compareResolved(Element element, Schema before, Schema after) {
        visitor.accept(new Comparison.OfSchema(element, before, after, alternativesChanged(before, after)));
        if (!mayShareType(before, after)) {
            return;
        }
        walkProperties(element, before, after);
        if (before.items() != null || after.items() != null) {
            walkSchema(element.items(), orAny(before.items()), orAny(after.items()));
        }
        if (before.additionalProperties() != null && after.additionalProperties() != null) {
            walkSchema(element.mapValues(), before.additionalProperties(), after.additionalProperties());
        }
    }

    private void walkProperties(Element element, Schema before, Schema after) {
        var old = visibleProperties(element.scope(), before, baseSchemas);
        var current = visibleProperties(element.scope(), after, headSchemas);
        for (var name : union(old.keySet(), current.keySet())) {
            var property = element.property(name);
            visitor.accept(new Comparison.OfProperty(property, old.get(name), current.get(name)));
            if (old.containsKey(name) && current.containsKey(name)) {
                walkSchema(property, before.properties().get(name), after.properties().get(name));
            }
        }
        findRenames(element, old, current);
    }

    private void findRenames(Element element, Map<String, Comparison.Property> old,
                             Map<String, Comparison.Property> current) {
        for (var removed : old.keySet()) {
            for (var added : current.keySet()) {
                if (!current.containsKey(removed) && !old.containsKey(added)
                        && PossibleRename.isLikely(removed, added)) {
                    renames.add(new PossibleRename(element.property(removed), element.property(added),
                            !old.get(removed).type().equals(current.get(added).type())));
                }
            }
        }
    }

    /** Un campo de solo lectura no forma parte de la petición, ni uno de solo escritura de la respuesta. */
    private static Map<String, Comparison.Property> visibleProperties(
            Scope scope, Schema schema, SchemaResolver resolver) {
        var visible = new TreeMap<String, Comparison.Property>();
        schema.properties().forEach((name, node) -> {
            var property = resolver.resolve(node);
            var hidden = scope.isWrittenByClient() ? property.readOnly() : property.writeOnly();
            if (!hidden) {
                visible.put(name, new Comparison.Property(schema.required().contains(name), describeType(property)));
            }
        });
        return visible;
    }

    private static String describeType(Schema schema) {
        var types = schema.types().isEmpty() ? "cualquiera" : String.join(" | ", schema.types());
        return schema.format() == null ? types : types + " (" + schema.format() + ")";
    }

    private boolean alternativesChanged(Schema before, Schema after) {
        return !sameAlternatives(before.oneOf(), after.oneOf())
                || !sameAlternatives(before.anyOf(), after.anyOf())
                || !unchanged.areSame(before.not(), after.not())
                || !java.util.Objects.equals(before.discriminator(), after.discriminator());
    }

    private boolean sameAlternatives(Set<SchemaNode> before, Set<SchemaNode> after) {
        return before.equals(after) && before.stream().allMatch(node -> unchanged.areSame(node, node));
    }

    private static boolean mayShareType(Schema before, Schema after) {
        return before.types().isEmpty() || after.types().isEmpty()
                || before.types().stream().anyMatch(after.types()::contains);
    }

    private static SchemaNode orAny(SchemaNode node) {
        return node == null ? Schema.ANY : node;
    }

    private static <T extends Comparable<T>> Set<T> union(Set<T> a, Set<T> b) {
        var all = new TreeSet<>(a);
        all.addAll(b);
        return all;
    }
}
