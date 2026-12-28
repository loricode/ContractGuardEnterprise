package com.contractguard.infrastructure.openapi;

import com.contractguard.application.contract.ContractFingerprinter;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.application.contract.InvalidContractException;
import com.contractguard.domain.contract.ApiContract;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.core.util.Yaml;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** Lee contratos OpenAPI 3.0 y 3.1 en JSON o YAML sin acceder nunca a la red ni a otros archivos. */
public class OpenApiContractReader implements ContractReader, ContractFingerprinter {

    static final int MAX_BYTES = 1024 * 1024;

    private static final ObjectMapper CANONICAL =
            new ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    @Override
    public ApiContract read(String source) {
        if (source.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw invalid("El contrato supera el máximo de 1 MB");
        }
        var document = parseDocument(source);
        var version = document.path("openapi").asText("");
        var dialect = SchemaDialect.forVersion(version).orElseThrow(() -> invalid(version.isEmpty()
                ? "Falta el campo openapi: no es un contrato OpenAPI 3"
                : "Versión de OpenAPI no admitida: " + version + ". Se admiten 3.0 y 3.1"));

        var referenceErrors = OpenApiReferences.findErrors(document);
        if (!referenceErrors.isEmpty()) {
            throw new InvalidContractException(referenceErrors);
        }

        var options = new ParseOptions();
        options.setResolve(false);
        var result = new OpenAPIV3Parser().readContents(source, null, options);
        if (result.getMessages() != null && !result.getMessages().isEmpty()) {
            throw new InvalidContractException(result.getMessages());
        }
        if (result.getOpenAPI() == null) {
            throw invalid("No se pudo interpretar el contrato");
        }
        return new ContractMapper(result.getOpenAPI(), new SchemaMapper(dialect)).map();
    }

    @Override
    public String fingerprint(String source) {
        try {
            // Como mapas y no como árbol: solo los mapas se escriben con las claves ordenadas.
            var document = CANONICAL.treeToValue(parseDocument(source), Object.class);
            var digest = MessageDigest.getInstance("SHA-256").digest(CANONICAL.writeValueAsBytes(document));
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("No se pudo calcular la huella del contrato", exception);
        }
    }

    private static JsonNode parseDocument(String source) {
        try {
            var mapper = source.stripLeading().startsWith("{") ? Json.mapper() : Yaml.mapper();
            var document = mapper.readTree(source);
            if (document == null || !document.isObject()) {
                throw invalid("El documento está vacío o no es un objeto");
            }
            return document;
        } catch (JsonProcessingException exception) {
            var location = exception.getLocation();
            var where = location == null ? "" : " en la línea " + location.getLineNr();
            throw invalid("El documento no es JSON o YAML válido" + where + ": " + exception.getOriginalMessage());
        }
    }

    private static InvalidContractException invalid(String error) {
        return new InvalidContractException(List.of(error));
    }
}
