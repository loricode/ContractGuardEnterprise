package com.contractguard.bootstrap.api;

import com.contractguard.application.contract.CompareContracts;
import com.contractguard.application.evaluation.EvaluationReport;
import com.contractguard.application.registry.ContractRegistry;
import com.contractguard.domain.registry.ContractRevision;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Contratos")
class ContractController {

    record NewRevision(
            @NotNull String content,
            @Pattern(regexp = "[0-9a-f]{40}|[0-9a-f]{64}", message = "debe ser un SHA completo") String commitSha) {
    }

    record ComparisonRequest(@NotNull String base, @NotNull String head) {
    }

    private final ContractRegistry registry;
    private final CompareContracts compareContracts;

    ContractController(ContractRegistry registry, CompareContracts compareContracts) {
        this.registry = registry;
        this.compareContracts = compareContracts;
    }

    @PostMapping("/services/{serviceId}/contracts")
    @SecurityRequirement(name = "apiKey")
    @Operation(summary = "Publica un contrato; si no cambió, devuelve la revisión vigente con 200")
    ResponseEntity<ContractRevision.Summary> publish(
            @PathVariable UUID serviceId, @Valid @RequestBody NewRevision request) {
        var result = registry.publish(serviceId, request.content(), request.commitSha());
        var summary = result.revision().summary();
        return result.created()
                ? ResponseEntity.created(URI.create(
                        "/api/v1/services/" + serviceId + "/contracts/" + summary.number())).body(summary)
                : ResponseEntity.ok(summary);
    }

    @GetMapping("/services/{serviceId}/contracts")
    List<ContractRevision.Summary> list(@PathVariable UUID serviceId) {
        return registry.list(serviceId);
    }

    @GetMapping("/services/{serviceId}/contracts/{number}")
    ContractRevision get(@PathVariable UUID serviceId, @PathVariable int number) {
        return registry.get(serviceId, number);
    }

    @PostMapping("/contracts/comparisons")
    @Operation(summary = "Compara dos contratos sin guardar nada")
    EvaluationReport.Comparison compare(@Valid @RequestBody ComparisonRequest request) {
        return EvaluationReport.Comparison.of(compareContracts.compare(request.base(), request.head()));
    }
}
