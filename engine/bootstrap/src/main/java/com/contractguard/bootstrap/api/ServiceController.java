package com.contractguard.bootstrap.api;

import com.contractguard.application.registry.ServiceRegistry;
import com.contractguard.domain.registry.Criticality;
import com.contractguard.domain.registry.RegisteredService;
import com.contractguard.domain.registry.ServiceStatus;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/services")
@Tag(name = "Servicios")
class ServiceController {

    private static final String REPOSITORY = "[^/\\s]+/[^/\\s]+";
    private static final String REPOSITORY_HELP = "debe tener la forma propietario/nombre";
    private static final String NOT_BLANK = "(?s).*\\S.*";

    record NewService(
            @NotNull UUID projectId,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 100) String ownerTeam,
            @NotNull Criticality criticality,
            ServiceStatus status,
            @Size(max = 200) @Pattern(regexp = REPOSITORY, message = REPOSITORY_HELP) String repository,
            @Size(max = 500) @Pattern(regexp = NOT_BLANK, message = "no puede estar vacío") String contractPath) {
    }

    /** El estado es obligatorio al modificar, para no volver a ACTIVE por omitirlo. */
    record ServiceUpdate(
            @NotBlank @Size(max = 100) String ownerTeam,
            @NotNull Criticality criticality,
            @NotNull ServiceStatus status,
            @Size(max = 200) @Pattern(regexp = REPOSITORY, message = REPOSITORY_HELP) String repository,
            @Size(max = 500) @Pattern(regexp = NOT_BLANK, message = "no puede estar vacío") String contractPath) {
    }

    private final ServiceRegistry registry;

    ServiceController(ServiceRegistry registry) {
        this.registry = registry;
    }

    @GetMapping
    List<RegisteredService> list(@RequestParam(required = false) UUID projectId) {
        return registry.list(projectId);
    }

    @GetMapping("/{id}")
    RegisteredService get(@PathVariable UUID id) {
        return registry.get(id);
    }

    @PostMapping
    @SecurityRequirement(name = "apiKey")
    ResponseEntity<RegisteredService> register(@Valid @RequestBody NewService request) {
        var service = registry.register(request.projectId(), request.name(), new ServiceRegistry.Details(
                request.ownerTeam(), request.criticality(), request.status(),
                request.repository(), request.contractPath()));
        return ResponseEntity.created(URI.create("/api/v1/services/" + service.id())).body(service);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = "apiKey")
    RegisteredService update(@PathVariable UUID id, @Valid @RequestBody ServiceUpdate request) {
        return registry.update(id, new ServiceRegistry.Details(request.ownerTeam(), request.criticality(),
                request.status(), request.repository(), request.contractPath()));
    }
}
