package com.contractguard.domain.analysis;

/** Efecto de un cambio de contrato sobre los clientes existentes, de menor a mayor gravedad. */
public enum Severity {
    COMPATIBLE,
    WARNING,
    BREAKING;

    public Severity worst(Severity other) {
        return compareTo(other) >= 0 ? this : other;
    }
}
