package com.contractguard.bootstrap.api;

import com.contractguard.application.NotFoundException;
import com.contractguard.application.github.AnalysisRepository;
import com.contractguard.application.insight.AnalysisQueries;
import com.contractguard.application.insight.CompatibilitySummary;
import com.contractguard.domain.risk.GateResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Análisis")
class AnalysisController {

    private static final int MAX_PAGE = 100;
    private static final Duration PERIOD = Duration.ofDays(30);

    private final AnalysisRepository analyses;
    private final AnalysisQueries queries;

    AnalysisController(AnalysisRepository analyses, AnalysisQueries queries) {
        this.analyses = analyses;
        this.queries = queries;
    }

    @GetMapping("/analyses")
    @Operation(summary = "Historial, del más reciente al más antiguo; 'before' continúa tras ese análisis")
    List<AnalysisQueries.Summary> list(
            @RequestParam(defaultValue = "") List<UUID> projectId,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) GateResult.Decision decision,
            @RequestParam(required = false) UUID before,
            @RequestParam(defaultValue = "25") int limit) {
        return queries.find(new AnalysisQueries.Filter(
                projectId, serviceId, decision, before, Math.max(1, Math.min(limit, MAX_PAGE))));
    }

    @GetMapping("/analyses/{id}")
    AnalysisRepository.Analysis get(@PathVariable UUID id) {
        return analyses.find(id).orElseThrow(() -> new NotFoundException("No existe el análisis " + id));
    }

    @GetMapping("/metrics/compatibility")
    @Operation(summary = "Compatibilidad de los últimos 30 días")
    CompatibilitySummary compatibility(@RequestParam(defaultValue = "") List<UUID> projectId) {
        var now = Instant.now();
        return queries.summarize(projectId, now.minus(PERIOD), now);
    }
}
