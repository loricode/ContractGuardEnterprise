package com.contractguard.domain.analysis.rules;

import com.contractguard.domain.analysis.CompatibilityRule;
import java.util.List;
import java.util.stream.Stream;

/** Conjunto de reglas de ContractGuard. */
public final class DefaultRules {

    private DefaultRules() {
    }

    public static List<CompatibilityRule<?>> all() {
        return Stream.concat(OperationRules.all().stream(), SchemaRules.all().stream()).toList();
    }
}
