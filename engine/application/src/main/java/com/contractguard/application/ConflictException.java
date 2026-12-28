package com.contractguard.application;

/** La solicitud es válida, pero contradice el estado actual del registro. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
