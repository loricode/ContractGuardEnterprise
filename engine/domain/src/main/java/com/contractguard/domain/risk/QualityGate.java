package com.contractguard.domain.risk;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.impact.AffectedService;
import com.contractguard.domain.impact.Impact;
import com.contractguard.domain.registry.ServiceStatus;
import java.util.List;
import java.util.stream.Collectors;

/** Bloquea cuando un cambio incompatible alcanza a un servicio en funcionamiento. No usa la puntuación. */
final class QualityGate {

    GateResult decide(ContractComparison comparison, Impact impact) {
        var broken = impact.affected().stream()
                .filter(affected -> affected.severity() == Severity.BREAKING).toList();
        var running = broken.stream()
                .filter(affected -> affected.service().status() == ServiceStatus.ACTIVE).toList();
        if (!running.isEmpty()) {
            return new GateResult(GateResult.Decision.BLOCKED, running.stream().map(QualityGate::blocked).toList());
        }
        return switch (comparison.worstSeverity()) {
            case COMPATIBLE -> new GateResult(GateResult.Decision.PASSED,
                    List.of(comparison.changes().isEmpty()
                            ? "No hay cambios de contrato" : "Todos los cambios son compatibles"));
            case WARNING -> warning("Hay cambios que conviene revisar antes de fusionar");
            case BREAKING -> broken.isEmpty()
                    ? warning("Hay cambios incompatibles, pero ningún consumidor registrado usa lo modificado. "
                            + "Pueden existir consumidores sin registrar")
                    : warning("Los cambios incompatibles solo afectan a servicios en desarrollo: "
                            + broken.stream().map(affected -> describe(affected)).collect(Collectors.joining(", ")));
        };
    }

    private static GateResult warning(String reason) {
        return new GateResult(GateResult.Decision.WARNING, List.of(reason));
    }

    private static String blocked(AffectedService affected) {
        var changes = affected.changes().stream()
                .filter(change -> change.severity() == Severity.BREAKING).toList();
        var text = describe(affected) + " está en funcionamiento y resultaría afectado";
        if (changes.isEmpty()) {
            return text + " a través de " + String.join(" → ", affected.path());
        }
        return text + " por " + changes.stream().map(QualityGate::describe).distinct()
                .collect(Collectors.joining(", "));
    }

    private static String describe(AffectedService affected) {
        return affected.service().name() + " (" + affected.service().project() + ")";
    }

    private static String describe(Change change) {
        var element = change.element();
        var operation = element.operation().method() + " " + element.path();
        return element.location().equals("operation") ? operation : operation + " " + element.location();
    }
}
