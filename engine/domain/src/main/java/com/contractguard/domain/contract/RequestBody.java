package com.contractguard.domain.contract;

import java.util.Map;

/** @param content esquema por tipo de contenido */
public record RequestBody(boolean required, Map<String, SchemaNode> content) {

    public RequestBody {
        content = Map.copyOf(content);
    }
}
