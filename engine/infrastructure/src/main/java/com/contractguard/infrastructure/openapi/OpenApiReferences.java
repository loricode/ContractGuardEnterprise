package com.contractguard.infrastructure.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Validación de las referencias antes de entregar el documento al parser. */
final class OpenApiReferences {

    private static final int MAX_REPORTED = 20;
    private static final Pattern SUPPORTED = Pattern.compile(
            "#/components/(schemas|parameters|responses|requestBodies|headers|examples|links|callbacks"
                    + "|securitySchemes|pathItems)/[^/]+");

    private OpenApiReferences() {
    }

    /** Rechaza lo que obligaría a leer otro archivo o URL, las rutas no admitidas y los destinos inexistentes. */
    static List<String> findErrors(JsonNode document) {
        var errors = new ArrayList<String>();
        var pending = new ArrayDeque<JsonNode>();
        pending.add(document);
        while (!pending.isEmpty() && errors.size() < MAX_REPORTED) {
            var node = pending.remove();
            var reference = node.get("$ref");
            if (reference != null && reference.isTextual()) {
                check(document, reference.asText(), errors);
            }
            node.forEach(pending::add);
        }
        return errors;
    }

    private static void check(JsonNode document, String reference, List<String> errors) {
        if (!reference.startsWith("#")) {
            errors.add("Referencia externa no admitida: " + reference);
        } else if (!SUPPORTED.matcher(reference).matches()) {
            errors.add("Referencia no admitida: " + reference);
        } else {
            var section = reference.split("/")[2];
            if (!document.path("components").path(section).has(componentName(reference))) {
                errors.add("La referencia no existe en el contrato: " + reference);
            }
        }
    }

    static String componentName(String reference) {
        var encoded = reference.substring(reference.lastIndexOf('/') + 1).replace("+", "%2B");
        return URLDecoder.decode(encoded, StandardCharsets.UTF_8).replace("~1", "/").replace("~0", "~");
    }
}
