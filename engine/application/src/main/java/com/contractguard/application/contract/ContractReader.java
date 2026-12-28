package com.contractguard.application.contract;

import com.contractguard.domain.contract.ApiContract;

/** Convierte el texto de un contrato en el modelo del dominio. */
public interface ContractReader {

    /** @throws InvalidContractException si no es un contrato admitido */
    ApiContract read(String source);
}
