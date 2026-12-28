package com.contractguard.domain.risk;

import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.impact.Impact;
import java.util.List;

/** Parte independiente de la puntuación de riesgo. */
interface RiskFactor {

    RiskScore.Contribution evaluate(ContractComparison comparison, Impact impact);

    static List<RiskFactor> all() {
        return List.of(RiskFactor::severity, RiskFactor::reach, RiskFactor::criticality);
    }

    private static RiskScore.Contribution severity(ContractComparison comparison, Impact impact) {
        var worst = comparison.worstSeverity();
        var points = worst == Severity.BREAKING ? 40 : worst == Severity.WARNING ? 20 : 0;
        return new RiskScore.Contribution("severity", points, 40, "Severidad máxima: " + worst);
    }

    private static RiskScore.Contribution reach(ContractComparison comparison, Impact impact) {
        var points = (int) Math.min(30, 5 * impact.directCount() + 2 * impact.transitiveCount());
        return new RiskScore.Contribution("reach", points, 30,
                "Consumidores directos: " + impact.directCount() + "; transitivos: " + impact.transitiveCount());
    }

    private static RiskScore.Contribution criticality(ContractComparison comparison, Impact impact) {
        var worst = impact.affected().stream()
                .map(affected -> affected.service().criticality()).max(Enum::compareTo);
        return new RiskScore.Contribution("criticality", worst.map(value -> value.ordinal() * 10).orElse(0), 30,
                worst.map(value -> "Criticidad máxima entre los afectados: " + value)
                        .orElse("Ningún servicio afectado"));
    }
}
