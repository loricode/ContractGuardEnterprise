package com.contractguard.bootstrap.api;

import com.contractguard.application.registry.DependencyRegistry;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.registry.Dependency;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Dependencias")
class DependencyController {

    record OperationUse(
            @NotNull HttpMethod method,
            @NotNull @Size(max = 500) @Pattern(regexp = "/.*", message = "debe empezar por /") String path,
            @Size(max = 500) List<@NotNull @Size(max = 500) String> fields,
            @Size(max = 200) String testSuite) {
    }

    record Declaration(@NotNull @Size(max = 1000) List<@NotNull @Valid OperationUse> operations) {
    }

    record DependencyResponse(UUID consumerId, UUID providerId, HttpMethod method, String path,
                              List<String> fields, String testSuite) {

        static DependencyResponse of(Dependency dependency) {
            return new DependencyResponse(dependency.consumerId(), dependency.providerId(),
                    dependency.operation().method(), dependency.path(), dependency.fields(),
                    dependency.testSuite());
        }
    }

    private final DependencyRegistry registry;

    DependencyController(DependencyRegistry registry) {
        this.registry = registry;
    }

    @GetMapping("/dependencies")
    @Operation(summary = "Todas las dependencias, para dibujar el grafo")
    List<DependencyResponse> list() {
        return registry.list().stream().map(DependencyResponse::of).toList();
    }

    @GetMapping("/services/{serviceId}/dependencies")
    @Operation(summary = "Operaciones que usa este servicio")
    List<DependencyResponse> dependencies(@PathVariable UUID serviceId) {
        return registry.usedBy(serviceId).stream().map(DependencyResponse::of).toList();
    }

    @GetMapping("/services/{serviceId}/consumers")
    @Operation(summary = "Usos que otros servicios hacen de este")
    List<DependencyResponse> consumers(@PathVariable UUID serviceId) {
        return registry.usersOf(serviceId).stream().map(DependencyResponse::of).toList();
    }

    @PutMapping("/services/{serviceId}/dependencies/{providerId}")
    @SecurityRequirement(name = "apiKey")
    @Operation(summary = "Sustituye las operaciones que este servicio usa del proveedor; una lista vacía las elimina")
    List<DependencyResponse> declare(@PathVariable UUID serviceId, @PathVariable UUID providerId,
                                     @Valid @RequestBody Declaration request) {
        var uses = request.operations().stream().map(use -> new DependencyRegistry.Use(
                use.method(), use.path(), use.fields() == null ? List.of() : use.fields(), use.testSuite())).toList();
        return registry.declare(serviceId, providerId, uses).stream().map(DependencyResponse::of).toList();
    }
}
