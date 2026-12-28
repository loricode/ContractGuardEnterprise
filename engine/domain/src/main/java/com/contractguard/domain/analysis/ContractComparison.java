package com.contractguard.domain.analysis;

import java.util.List;

/** Resultado ordenado y determinista de comparar dos contratos. */
public record ContractComparison(
        List<Change> changes, List<PossibleRename> possibleRenames, List<RecursiveLocation> recursiveLocations) {

    public ContractComparison {
        changes = List.copyOf(changes);
        possibleRenames = List.copyOf(possibleRenames);
        recursiveLocations = List.copyOf(recursiveLocations);
    }

    public Severity worstSeverity() {
        return changes.stream().map(Change::severity).reduce(Severity.COMPATIBLE, Severity::worst);
    }
}
