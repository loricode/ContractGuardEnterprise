package com.contractguard.application;

import java.util.function.Supplier;

/** Ejecuta un trabajo en una transacción: si falla, no se guarda nada. */
public interface UnitOfWork {

    <T> T execute(Supplier<T> work);
}
