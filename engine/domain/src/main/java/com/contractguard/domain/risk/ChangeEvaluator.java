package com.contractguard.domain.risk;

import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.impact.DependencyGraph;
import com.contractguard.domain.impact.Impact;
import com.contractguard.domain.impact.ImpactAnalyzer;
import java.util.UUID;

/** Reúne impacto, riesgo y decisión para los cambios de un servicio. */
public final class ChangeEvaluator {

    private final ImpactAnalyzer impactAnalyzer = new ImpactAnalyzer();
    private final QualityGate gate = new QualityGate();

    public ChangeEvaluation evaluate(UUID serviceId, ContractComparison comparison, DependencyGraph graph) {
        return assess(comparison, impactAnalyzer.analyze(serviceId, comparison, graph));
    }

    ChangeEvaluation assess(ContractComparison comparison, Impact impact) {
        var risk = RiskScore.of(RiskFactor.all().stream()
                .map(factor -> factor.evaluate(comparison, impact)).toList());
        return new ChangeEvaluation(comparison, impact, risk, gate.decide(comparison, impact));
    }
}
