package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.ApiContract;
import java.util.List;
import java.util.TreeSet;

/** Aplica las reglas de compatibilidad a cada par de elementos de dos contratos. */
public final class ContractComparator {

    private final List<CompatibilityRule<?>> rules;

    public ContractComparator(List<CompatibilityRule<?>> rules) {
        this.rules = List.copyOf(rules);
        if (this.rules.stream().map(CompatibilityRule::id).distinct().count() != this.rules.size()) {
            throw new IllegalArgumentException("Hay reglas con el mismo identificador");
        }
    }

    public ContractComparison compare(ApiContract base, ApiContract head) {
        // Un conjunto: el mismo cambio puede aparecer en varios códigos o tipos de contenido.
        var changes = new TreeSet<Change>();
        var walker = new ContractWalker(base, head,
                comparison -> rules.forEach(rule -> apply(rule, comparison, changes)));
        walker.walk();
        return new ContractComparison(
                List.copyOf(changes), List.copyOf(walker.renames()), walker.recursiveLocations());
    }

    private static <T extends Comparison> void apply(
            CompatibilityRule<T> rule, Comparison comparison, TreeSet<Change> changes) {
        if (rule.target().isInstance(comparison)) {
            rule.evaluate(rule.target().cast(comparison)).ifPresent(finding -> changes.add(new Change(
                    rule.id(), finding.severity(), comparison.element(),
                    finding.previous(), finding.current(), finding.explanation())));
        }
    }
}
