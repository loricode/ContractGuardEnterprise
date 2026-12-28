package com.contractguard.application.contract;

import java.util.List;

public class InvalidContractException extends RuntimeException {

    private final transient List<String> errors;

    public InvalidContractException(List<String> errors) {
        super("Contrato no válido: " + String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
