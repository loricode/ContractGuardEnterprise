package com.contractguard.domain.analysis;

/** Parte de la operación a la que afecta un cambio. */
public enum Scope {
    OPERATION,
    PARAMETER,
    REQUEST,
    RESPONSE;

    /** En la petición escribe el cliente; en la respuesta, el proveedor. */
    public boolean isWrittenByClient() {
        return this == PARAMETER || this == REQUEST;
    }
}
