package com.contractguard.application.contract;

import java.util.List;

/** Uno o ambos contratos de una comparación no son válidos. Una lista vacía indica que ese contrato lo es. */
public class InvalidComparisonException extends RuntimeException {

    private final transient List<String> baseErrors;
    private final transient List<String> headErrors;

    public InvalidComparisonException(List<String> baseErrors, List<String> headErrors) {
        super("La comparación contiene contratos no válidos");
        this.baseErrors = List.copyOf(baseErrors);
        this.headErrors = List.copyOf(headErrors);
    }

    public List<String> baseErrors() {
        return baseErrors;
    }

    public List<String> headErrors() {
        return headErrors;
    }
}
