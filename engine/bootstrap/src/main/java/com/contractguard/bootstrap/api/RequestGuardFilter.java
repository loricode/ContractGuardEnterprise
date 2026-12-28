package com.contractguard.bootstrap.api;

import com.contractguard.bootstrap.config.ApiProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Exige la clave en todo lo que no sea una lectura, salvo en las consultas que usan POST y no guardan nada.
 * Una ruta nueva queda protegida de forma predeterminada.
 */
@Component
class RequestGuardFilter extends OncePerRequestFilter {

    /** Dos contratos de 1 MB escritos como texto JSON. */
    private static final long MAX_BODY_BYTES = 5L * 1024 * 1024;
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Pattern STATELESS_POST = Pattern.compile(
            "/api/v1/contracts/comparisons|/api/v1/services/[0-9a-fA-F-]{36}/evaluations");

    private final byte[] apiKey;

    RequestGuardFilter(ApiProperties properties) {
        this.apiKey = properties.apiKey().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (READ_METHODS.contains(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        var stateless = request.getMethod().equals("POST")
                && STATELESS_POST.matcher(request.getRequestURI()).matches();
        if (!stateless && !hasValidKey(request)) {
            reject(response, HttpStatus.UNAUTHORIZED, "Falta la cabecera X-API-Key o no es válida");
        } else if (request.getContentLengthLong() < 0 && request.getHeader("Transfer-Encoding") != null) {
            reject(response, HttpStatus.LENGTH_REQUIRED, "La solicitud debe indicar Content-Length");
        } else if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            reject(response, HttpStatus.valueOf(413), "La solicitud supera el máximo de 5 MB");
        } else {
            chain.doFilter(request, response);
        }
    }

    private boolean hasValidKey(HttpServletRequest request) {
        var received = request.getHeader("X-API-Key");
        return received != null && MessageDigest.isEqual(apiKey, received.getBytes(StandardCharsets.UTF_8));
    }

    private static void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}"
                .formatted(status.getReasonPhrase(), status.value(), detail));
    }
}
