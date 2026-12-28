package com.contractguard.infrastructure.openapi;

import com.contractguard.application.contract.InvalidContractException;
import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.contract.Operation;
import com.contractguard.domain.contract.OperationKey;
import com.contractguard.domain.contract.Parameter;
import com.contractguard.domain.contract.RequestBody;
import com.contractguard.domain.contract.SchemaNode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/** Convierte un documento OpenAPI ya validado al modelo del dominio. */
final class ContractMapper {

    private static final int MAX_REFERENCE_CHAIN = 20;

    private final OpenAPI source;
    private final Components components;
    private final SchemaMapper schemas;

    ContractMapper(OpenAPI source, SchemaMapper schemas) {
        this.source = source;
        this.components = source.getComponents() == null ? new Components() : source.getComponents();
        this.schemas = schemas;
    }

    ApiContract map() {
        var operations = new LinkedHashMap<OperationKey, Operation>();
        orEmpty(source.getPaths()).forEach((path, item) -> {
            var resolved = follow(item, PathItem::get$ref, components.getPathItems());
            resolved.readOperationsMap().forEach((method, operation) -> {
                var mapped = mapOperation(path, HttpMethod.valueOf(method.name()), resolved, operation);
                if (operations.putIfAbsent(mapped.key(), mapped) != null) {
                    throw new InvalidContractException(List.of(
                            "Hay dos rutas equivalentes para " + method + " " + path));
                }
            });
        });
        var shared = new TreeMap<String, SchemaNode>();
        orEmpty(components.getSchemas()).forEach((name, schema) -> shared.put(name, schemas.map(schema)));
        return ApiContract.of(source.getInfo().getVersion(), operations.values(), shared);
    }

    private Operation mapOperation(
            String path, HttpMethod method, PathItem item, io.swagger.v3.oas.models.Operation operation) {
        var responses = new TreeMap<String, Map<String, SchemaNode>>();
        orEmpty(operation.getResponses()).forEach((status, response) -> responses.put(
                status.equals("default") ? status : status.toUpperCase(Locale.ROOT),
                mapContent(follow(response, ApiResponse::get$ref, components.getResponses()).getContent())));
        return new Operation(OperationKey.of(method, path), path, Boolean.TRUE.equals(operation.getDeprecated()),
                mapParameters(path, item, operation), mapRequestBody(operation), responses, mapSecurity(operation));
    }

    private List<Parameter> mapParameters(
            String path, PathItem item, io.swagger.v3.oas.models.Operation operation) {
        // Los de la operación sustituyen a los de la ruta con la misma identidad.
        var result = new LinkedHashMap<String, Parameter>();
        var declared = new ArrayList<io.swagger.v3.oas.models.parameters.Parameter>();
        declared.addAll(orEmpty(item.getParameters()));
        declared.addAll(orEmpty(operation.getParameters()));
        for (var candidate : declared) {
            var parameter = follow(candidate,
                    io.swagger.v3.oas.models.parameters.Parameter::get$ref, components.getParameters());
            var location = Parameter.Location.valueOf(parameter.getIn().toUpperCase(Locale.ROOT));
            var key = switch (location) {
                case PATH -> positionInPath(path, parameter.getName());
                case HEADER -> parameter.getName().toLowerCase(Locale.ROOT);
                default -> parameter.getName();
            };
            var schema = parameter.getSchema() == null && parameter.getContent() != null
                    ? parameter.getContent().values().stream().findFirst().map(media -> media.getSchema()).orElse(null)
                    : parameter.getSchema();
            result.put(location + ":" + key, new Parameter(location, key, parameter.getName(),
                    Boolean.TRUE.equals(parameter.getRequired()), schemas.map(schema)));
        }
        return List.copyOf(result.values());
    }

    private static String positionInPath(String path, String name) {
        var index = path.indexOf("{" + name + "}");
        return index < 0 ? name : String.valueOf(path.substring(0, index).chars().filter(c -> c == '{').count());
    }

    private RequestBody mapRequestBody(io.swagger.v3.oas.models.Operation operation) {
        if (operation.getRequestBody() == null) {
            return null;
        }
        var body = follow(operation.getRequestBody(),
                io.swagger.v3.oas.models.parameters.RequestBody::get$ref, components.getRequestBodies());
        return new RequestBody(Boolean.TRUE.equals(body.getRequired()), mapContent(body.getContent()));
    }

    private Map<String, SchemaNode> mapContent(Content content) {
        var result = new TreeMap<String, SchemaNode>();
        orEmpty(content).forEach((type, media) -> result.put(
                type.split(";")[0].strip().toLowerCase(Locale.ROOT), schemas.map(media.getSchema())));
        return result;
    }

    private Set<Set<String>> mapSecurity(io.swagger.v3.oas.models.Operation operation) {
        List<SecurityRequirement> declared =
                operation.getSecurity() != null ? operation.getSecurity() : orEmpty(source.getSecurity());
        var alternatives = new HashSet<Set<String>>();
        for (var requirement : declared) {
            var needed = new HashSet<String>();
            requirement.forEach((name, scopes) -> {
                var credential = describe(name);
                needed.add(credential);
                orEmpty(scopes).forEach(scope -> needed.add(credential + " [" + scope + "]"));
            });
            alternatives.add(Set.copyOf(needed));
        }
        return alternatives;
    }

    /** Describe la credencial real: renombrar un esquema de seguridad no es un cambio para el cliente. */
    private String describe(String name) {
        var scheme = orEmpty(components.getSecuritySchemes()).get(name);
        if (scheme == null) {
            throw new InvalidContractException(List.of("Esquema de seguridad no definido: " + name));
        }
        scheme = follow(scheme, SecurityScheme::get$ref, components.getSecuritySchemes());
        if (scheme.getType() == null) {
            return name;
        }
        return switch (scheme.getType()) {
            case APIKEY -> "apiKey " + scheme.getIn() + " " + scheme.getName();
            case HTTP -> "http " + String.valueOf(scheme.getScheme()).toLowerCase(Locale.ROOT);
            default -> scheme.getType().toString();
        };
    }

    private static <T> T follow(T candidate, Function<T, String> reference, Map<String, T> definitions) {
        var current = candidate;
        for (int i = 0; i < MAX_REFERENCE_CHAIN; i++) {
            if (reference.apply(current) == null) {
                return current;
            }
            var name = OpenApiReferences.componentName(reference.apply(current));
            current = definitions == null ? null : definitions.get(name);
            if (current == null) {
                throw new InvalidContractException(List.of("Referencia de tipo incorrecto: " + name));
            }
        }
        throw new InvalidContractException(List.of("Referencia circular entre componentes"));
    }

    private static <K, V> Map<K, V> orEmpty(Map<K, V> map) {
        return map == null ? Map.of() : map;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
