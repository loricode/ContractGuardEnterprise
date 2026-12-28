package com.contractguard.application.contract;

/** Identifica el contenido de un contrato sin tener en cuenta su formato ni el orden de sus claves. */
public interface ContractFingerprinter {

    /** @return SHA-256 en hexadecimal */
    String fingerprint(String source);
}
