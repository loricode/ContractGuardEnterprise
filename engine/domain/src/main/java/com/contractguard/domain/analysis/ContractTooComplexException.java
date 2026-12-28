package com.contractguard.domain.analysis;

/** El contrato supera los límites que garantizan que el análisis termine en un tiempo razonable. */
public class ContractTooComplexException extends RuntimeException {

    public ContractTooComplexException() {
        super("El contrato tiene demasiados esquemas anidados para analizarlo");
    }
}
