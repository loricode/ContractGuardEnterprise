package com.contractguard.bootstrap.api;

import com.contractguard.application.registry.ProjectRegistry;
import com.contractguard.domain.registry.Project;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Proyectos")
class ProjectController {

    record NewProject(@NotBlank @Size(max = 100) String name, @Size(max = 1000) String description) {
    }

    private final ProjectRegistry registry;

    ProjectController(ProjectRegistry registry) {
        this.registry = registry;
    }

    @GetMapping
    List<Project> list() {
        return registry.list();
    }

    @GetMapping("/{id}")
    Project get(@PathVariable UUID id) {
        return registry.get(id);
    }

    @PostMapping
    @SecurityRequirement(name = "apiKey")
    ResponseEntity<Project> create(@Valid @RequestBody NewProject request) {
        var project = registry.create(request.name(), request.description());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + project.id())).body(project);
    }

    @PutMapping("/{id}/relations/{otherId}")
    @SecurityRequirement(name = "apiKey")
    Project relate(@PathVariable UUID id, @PathVariable UUID otherId) {
        return registry.relate(id, otherId);
    }

    @DeleteMapping("/{id}/relations/{otherId}")
    @SecurityRequirement(name = "apiKey")
    Project unrelate(@PathVariable UUID id, @PathVariable UUID otherId) {
        return registry.unrelate(id, otherId);
    }
}
