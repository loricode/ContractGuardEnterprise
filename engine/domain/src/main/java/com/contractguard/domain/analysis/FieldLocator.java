package com.contractguard.domain.analysis;

import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.SchemaNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Busca en un contrato los campos que declaran los consumidores. */
public final class FieldLocator {

    private static final Pattern FIELD =
            Pattern.compile("(request|response)(\\[]|\\{}|\\.[^.\\[\\]{}\\s]+)+");
    private static final Pattern STEP = Pattern.compile("\\[]|\\{}|\\.[^.\\[\\]{}\\s]+");

    private final SchemaResolver resolver;

    public FieldLocator(ApiContract contract) {
        this.resolver = new SchemaResolver(contract.schemas());
    }

    public static boolean isWellFormed(String field) {
        return FIELD.matcher(field).matches();
    }

    /** Dentro de una composición oneOf o anyOf no puede afirmarse que un campo falte: se da por existente. */
    public boolean exists(Operation operation, String field) {
        var steps = STEP.matcher(field).results().map(match -> match.group()).toList();
        return roots(operation, field.startsWith("request")).stream().anyMatch(root -> exists(root, steps));
    }

    private static Collection<SchemaNode> roots(Operation operation, boolean request) {
        if (request) {
            return operation.requestBody() == null ? List.of() : operation.requestBody().content().values();
        }
        var roots = new ArrayList<SchemaNode>();
        for (Map.Entry<String, Map<String, SchemaNode>> response : operation.responses().entrySet()) {
            if (operation.isSuccess(response.getKey())) {
                roots.addAll(response.getValue().values());
            }
        }
        return roots;
    }

    private boolean exists(SchemaNode root, List<String> steps) {
        var current = root;
        for (var step : steps) {
            var schema = resolver.resolve(current);
            var next = switch (step) {
                case "[]" -> schema.items();
                case "{}" -> schema.additionalProperties();
                default -> schema.properties().get(step.substring(1));
            };
            if (next == null) {
                return schema.hasAlternatives();
            }
            current = next;
        }
        return true;
    }
}
