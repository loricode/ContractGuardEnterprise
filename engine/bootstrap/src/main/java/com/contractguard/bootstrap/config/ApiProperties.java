package com.contractguard.bootstrap.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Sin una clave válida la aplicación no arranca, en lugar de quedar abierta. */
@Validated
@ConfigurationProperties("contractguard")
public record ApiProperties(@NotBlank @Size(min = 16) String apiKey, @NotBlank String dashboardUrl, String webhookUrl) {

    @Override
    public String toString() {
        return "ApiProperties[apiKey=***]";
    }
}
