package com.contractguard.infrastructure.persistence;

import com.contractguard.application.ConflictException;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;

/** Traduce las restricciones de unicidad de PostgreSQL, que son la garantía real ante solicitudes simultáneas. */
final class Constraints {

    private static final Map<String, String> MESSAGES = Map.of(
            "ux_project_name", "Ya existe un proyecto con ese nombre",
            "ux_github_connection_name", "Ya existe una conexión con ese nombre",
            "ux_service_name", "Ya existe un servicio con ese nombre",
            "ux_service_repository", "Ese repositorio ya está asociado a otro servicio");

    private Constraints() {
    }

    static void flush(EntityManager entityManager) {
        try {
            entityManager.flush();
        } catch (ConstraintViolationException exception) {
            var name = exception.getConstraintName();
            var message = name == null ? null : MESSAGES.get(name.substring(name.lastIndexOf('.') + 1));
            if (message == null) {
                throw exception;
            }
            throw new ConflictException(message);
        }
    }
}
