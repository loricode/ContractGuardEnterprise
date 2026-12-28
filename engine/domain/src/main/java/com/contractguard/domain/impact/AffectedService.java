package com.contractguard.domain.impact;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.Severity;
import java.util.List;

/**
 * @param severity el cambio más grave que alcanza al servicio, de forma directa o transitiva
 * @param path     nombres desde el proveedor modificado, por el camino más corto de ese impacto
 * @param changes  cambios que lo afectan directamente; vacío si el impacto es transitivo
 */
public record AffectedService(
        ServiceNode service, Kind kind, Severity severity, List<String> path, List<Change> changes) {

    public enum Kind {
        /** El cambio afecta a algo que el consumidor declaró usar. */
        CONFIRMED,
        /** El consumidor usa la operación, pero no se sabe si usa lo modificado. */
        POTENTIAL,
        /** Depende de otro servicio afectado. */
        TRANSITIVE
    }

    public AffectedService {
        path = List.copyOf(path);
        changes = List.copyOf(changes);
    }

    public boolean isDirect() {
        return kind != Kind.TRANSITIVE;
    }
}
