package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.Schema;
import com.contractguard.domain.contract.SchemaNode;
import com.contractguard.domain.contract.SchemaReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Determina qué esquemas son idénticos en ambos contratos, incluido todo lo que referencian.
 * Permite omitirlos en el recorrido, que sin esto crece de forma exponencial con esquemas muy enlazados.
 */
final class UnchangedSchemas {

    private final Set<String> changed = new HashSet<>();

    UnchangedSchemas(Map<String, SchemaNode> base, Map<String, SchemaNode> head) {
        var names = new HashSet<>(base.keySet());
        names.addAll(head.keySet());

        var usedBy = new HashMap<String, Set<String>>();
        var pending = new ArrayDeque<String>();
        for (var name : names) {
            if (!Objects.equals(base.get(name), head.get(name))) {
                pending.add(name);
            } else {
                references(base.get(name)).forEach(
                        used -> usedBy.computeIfAbsent(used, key -> new HashSet<>()).add(name));
            }
        }
        while (!pending.isEmpty()) {
            var name = pending.remove();
            if (changed.add(name)) {
                pending.addAll(usedBy.getOrDefault(name, Set.of()));
            }
        }
    }

    boolean areSame(SchemaNode base, SchemaNode head) {
        return Objects.equals(base, head)
                && (base == null || references(base).stream().noneMatch(changed::contains));
    }

    private static Set<String> references(SchemaNode node) {
        var found = new HashSet<String>();
        var pending = new ArrayDeque<SchemaNode>();
        pending.add(node);
        while (!pending.isEmpty()) {
            var current = pending.remove();
            if (current instanceof SchemaReference reference) {
                found.add(reference.name());
            } else {
                pending.addAll(((Schema) current).children());
            }
        }
        return found;
    }
}
