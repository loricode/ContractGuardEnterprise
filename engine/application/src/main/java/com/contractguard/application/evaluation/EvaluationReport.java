package com.contractguard.application.evaluation;

import com.contractguard.domain.analysis.Change;
import com.contractguard.domain.analysis.ContractComparison;
import com.contractguard.domain.analysis.PossibleRename;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.contract.HttpMethod;
import com.contractguard.domain.impact.AffectedService;
import com.contractguard.domain.impact.RecommendedTest;
import com.contractguard.domain.impact.ServiceNode;
import com.contractguard.domain.risk.ChangeEvaluation;
import com.contractguard.domain.risk.GateResult;
import com.contractguard.domain.risk.RiskScore;
import java.util.List;

/** Resultado completo de una evaluación, tal como se muestra y se conserva. */
public record EvaluationReport(
        GateResult.Decision decision, List<String> reasons, RiskScore risk, Comparison comparison,
        List<Affected> affectedServices, List<RecommendedTest> recommendedTests) {

    public record Comparison(Severity severity, List<ChangeView> changes, List<RenameView> possibleRenames) {

        public static Comparison of(ContractComparison comparison) {
            return new Comparison(comparison.worstSeverity(),
                    comparison.changes().stream().map(ChangeView::of).toList(),
                    comparison.possibleRenames().stream().map(RenameView::of).toList());
        }
    }

    public record ChangeView(String rule, Severity severity, HttpMethod method, String path, String location,
                      String previous, String current, String explanation) {

        public static ChangeView of(Change change) {
            var element = change.element();
            return new ChangeView(change.rule(), change.severity(), element.operation().method(), element.path(),
                    element.location(), change.previous(), change.current(), change.explanation());
        }
    }

    public record RenameView(HttpMethod method, String path, String from, String to, boolean typeChanged) {

        public static RenameView of(PossibleRename rename) {
            return new RenameView(rename.from().operation().method(), rename.from().path(),
                    rename.from().location(), rename.to().location(), rename.typeChanged());
        }
    }

    public record Affected(ServiceNode service, AffectedService.Kind kind, Severity severity, List<String> path,
                    List<ChangeView> changes) {

        public static Affected of(AffectedService affected) {
            return new Affected(affected.service(), affected.kind(), affected.severity(), affected.path(),
                    affected.changes().stream().map(ChangeView::of).toList());
        }
    }

    /** Informe sin cambios, para cuando no hay nada que comparar. */
    public static EvaluationReport unchanged(GateResult gate) {
        return new EvaluationReport(gate.decision(), gate.reasons(), RiskScore.none(),
                new Comparison(Severity.COMPATIBLE, List.of(), List.of()), List.of(), List.of());
    }

    public static EvaluationReport of(ChangeEvaluation evaluation) {
        return new EvaluationReport(evaluation.gate().decision(), evaluation.gate().reasons(), evaluation.risk(),
                Comparison.of(evaluation.comparison()),
                evaluation.impact().affected().stream().map(Affected::of).toList(),
                evaluation.impact().recommendedTests());
    }
}
