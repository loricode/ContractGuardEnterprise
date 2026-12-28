package com.contractguard.bootstrap.api;

import com.contractguard.application.registry.GithubConnectionRegistry;
import com.contractguard.bootstrap.config.ApiProperties;
import com.contractguard.domain.registry.GithubConnection;
import com.contractguard.domain.registry.Project;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Conexiones de GitHub")
class GithubConnectionController {

    record NewConnection(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) @Pattern(regexp = "https?://[A-Za-z0-9.-]+(:[0-9]{1,5})?(/[A-Za-z0-9._/-]*)?",
                    message = "debe ser una URL http o https sin credenciales ni parámetros") String apiUrl) {
    }

    /** @param webhookUrl dirección que debe configurarse en GitHub, o {@code null} si se desconoce la base */
    record ConnectionView(UUID id, String name, String apiUrl, String secretRef, String webhookUrl) {
    }

    private final GithubConnectionRegistry registry;
    private final String webhookBase;

    GithubConnectionController(GithubConnectionRegistry registry, ApiProperties properties) {
        this.registry = registry;
        this.webhookBase = properties.webhookUrl();
    }

    @GetMapping("/github-connections")
    List<ConnectionView> list() {
        return registry.list().stream().map(this::view).toList();
    }

    @PostMapping("/github-connections")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "apiKey")
    ConnectionView create(@Valid @RequestBody NewConnection request) {
        return view(registry.create(request.name(),
                request.apiUrl() == null ? "https://api.github.com" : request.apiUrl()));
    }

    @PutMapping("/projects/{projectId}/github-connection/{connectionId}")
    @SecurityRequirement(name = "apiKey")
    Project assign(@PathVariable UUID projectId, @PathVariable UUID connectionId) {
        return registry.assign(projectId, connectionId);
    }

    @DeleteMapping("/projects/{projectId}/github-connection")
    @SecurityRequirement(name = "apiKey")
    Project unassign(@PathVariable UUID projectId) {
        return registry.unassign(projectId);
    }

    private ConnectionView view(GithubConnection connection) {
        var url = webhookBase == null || webhookBase.isBlank()
                ? null : webhookBase.replaceAll("/+$", "") + "/webhooks/" + connection.id();
        return new ConnectionView(
                connection.id(), connection.name(), connection.apiUrl(), connection.secretRef(), url);
    }
}
