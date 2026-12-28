package com.contractguard.domain.contract;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @param path        ruta tal como aparece en el contrato
 * @param requestBody cuerpo de la petición, o {@code null}
 * @param responses   contenido por código de respuesta y tipo de contenido
 * @param security    alternativas de autenticación; vacío significa acceso anónimo
 */
public record Operation(
        OperationKey key,
        String path,
        boolean deprecated,
        List<Parameter> parameters,
        RequestBody requestBody,
        Map<String, Map<String, SchemaNode>> responses,
        Set<Set<String>> security) {

    public Operation {
        parameters = List.copyOf(parameters);
        responses = Map.copyOf(responses);
        security = Set.copyOf(security);
    }

    /** Si no se declara ningún código 2xx, {@code default} describe la respuesta correcta. */
    public boolean isSuccess(String status) {
        return status.startsWith("2")
                || status.equals("default") && responses.keySet().stream().noneMatch(code -> code.startsWith("2"));
    }
}
