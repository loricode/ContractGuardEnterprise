package com.contractguard.application.github;

import com.contractguard.application.evaluation.EvaluationReport;
import com.contractguard.application.evaluation.EvaluationReport.Affected;
import com.contractguard.application.evaluation.EvaluationReport.ChangeView;
import com.contractguard.domain.analysis.Severity;
import com.contractguard.domain.risk.GateResult;
import com.contractguard.domain.risk.RiskLevel;
import java.util.List;
import java.util.function.Function;

/** Redacta el comentario del Pull Request. Todo dato procedente de contratos o del registro se neutraliza. */
final class CommentRenderer {

    private static final int MAX_ROWS = 25;
    private static final int MAX_CELL = 200;
    /** GitHub admite 65 536 caracteres. */
    private static final int MAX_LENGTH = 60_000;

    private CommentRenderer() {
    }

    static String render(EvaluationReport report, String headSha, String targetUrl) {
        var text = new StringBuilder();
        text.append("## ContractGuard: ").append(title(report.decision())).append("\n\n");
        text.append("**Riesgo:** ").append(report.risk().score()).append("/100 (")
                .append(level(report.risk().level())).append(") · **Commit:** `").append(headSha, 0, 7).append("`\n\n");
        report.reasons().stream().limit(MAX_ROWS)
                .forEach(reason -> text.append("- ").append(plain(reason)).append('\n'));

        // Primero lo que puede romper a alguien; lo compatible solo se cuenta.
        var relevant = report.comparison().changes().stream()
                .filter(change -> change.severity() != Severity.COMPATIBLE)
                .sorted((a, b) -> b.severity().compareTo(a.severity())).toList();
        table(text, "Cambios que revisar", "Severidad | Operación | Ubicación | Explicación", relevant,
                CommentRenderer::changeRow);
        var compatible = report.comparison().changes().size() - relevant.size();
        if (compatible > 0) {
            text.append("\nCambios compatibles: ").append(compatible).append(".\n");
        }
        table(text, "Servicios afectados", "Servicio | Proyecto | Estado | Impacto | Camino",
                report.affectedServices(), CommentRenderer::affectedRow);
        table(text, "Pruebas recomendadas", "Consumidor | Operación | Suite", report.recommendedTests(),
                test -> code(test.consumer()) + " | " + code(test.method() + " " + test.path()) + " | "
                        + (test.suite() == null ? "sin suite registrada" : code(test.suite())));
        if (text.length() > MAX_LENGTH) {
            text.setLength(text.lastIndexOf("\n", MAX_LENGTH));
            text.append("\n\nEl resto no cabe en un comentario.\n");
        }
        text.append("\n[Ver el análisis completo](").append(targetUrl).append(")\n");
        return text.toString();
    }

    static String renderErrors(String title, List<String> errors, String headSha, String targetUrl) {
        var text = new StringBuilder("## ContractGuard: ").append(title).append("\n\n**Commit:** `")
                .append(headSha, 0, 7).append("`\n\n");
        errors.stream().limit(MAX_ROWS).forEach(error -> text.append("- ").append(plain(error)).append('\n'));
        return text.append("\n[Ver el análisis completo](").append(targetUrl).append(")\n").toString();
    }

    private static String level(RiskLevel level) {
        return switch (level) {
            case LOW -> "bajo";
            case MEDIUM -> "medio";
            case HIGH -> "alto";
            case CRITICAL -> "crítico";
        };
    }

    private static String title(GateResult.Decision decision) {
        return switch (decision) {
            case PASSED -> "aprobado";
            case WARNING -> "aprobado con advertencias";
            case BLOCKED -> "bloqueado";
        };
    }

    private static String changeRow(ChangeView change) {
        return (change.severity() == Severity.BREAKING ? "Incompatible" : "Advertencia") + " | "
                + code(change.method() + " " + change.path()) + " | " + code(change.location()) + " | "
                + plain(change.explanation());
    }

    private static String affectedRow(Affected affected) {
        var kind = switch (affected.kind()) {
            case CONFIRMED -> "Confirmado";
            case POTENTIAL -> "Posible";
            case TRANSITIVE -> "Indirecto";
        };
        var status = switch (affected.service().status()) {
            case ACTIVE -> "En funcionamiento";
            case DEVELOPMENT -> "En desarrollo";
            case RETIRED -> "Retirado";
        };
        return code(affected.service().name()) + " | " + code(affected.service().project()) + " | " + status + " | "
                + kind + " | " + code(String.join(" → ", affected.path()));
    }

    private static <T> void table(
            StringBuilder text, String title, String header, List<T> rows, Function<T, String> render) {
        if (rows.isEmpty()) {
            return;
        }
        text.append("\n### ").append(title).append("\n\n| ").append(header).append(" |\n|")
                .append(" --- |".repeat(header.split("\\|").length)).append('\n');
        rows.stream().limit(MAX_ROWS).forEach(row -> text.append("| ").append(render.apply(row)).append(" |\n"));
        if (rows.size() > MAX_ROWS) {
            text.append("\nY ").append(rows.size() - MAX_ROWS).append(" más en el análisis completo.\n");
        }
    }

    /** Dentro de un bloque de código GitHub no interpreta menciones, enlaces ni HTML. */
    private static String code(String value) {
        return "`" + shorten(value).replace("`", "'").replace("|", "\\|") + "`";
    }

    private static String plain(String value) {
        return shorten(value).replaceAll("([\\\\`*_\\[\\]<>|#~])", "\\\\$1").replace("@", "@\u200B")
                .replace("://", ":\u200B//").replace("www.", "www\u200B.");
    }

    private static String shorten(String value) {
        var line = value.replaceAll("\\s+", " ").strip();
        return line.length() <= MAX_CELL ? line : line.substring(0, MAX_CELL - 1) + "…";
    }
}
