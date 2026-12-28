package com.contractguard.domain.registry;

import com.contractguard.domain.contract.OperationKey;
import java.util.List;
import java.util.UUID;

/**
 * Uso que un consumidor hace de una operación de un proveedor.
 *
 * @param fields    campos usados; vacío significa que el consumidor no los declaró
 * @param testSuite suite de pruebas de contrato, o {@code null}
 */
public record Dependency(
        UUID consumerId, UUID providerId, OperationKey operation, String path, List<String> fields,
        String testSuite) {

    public Dependency {
        fields = List.copyOf(fields);
    }
}
