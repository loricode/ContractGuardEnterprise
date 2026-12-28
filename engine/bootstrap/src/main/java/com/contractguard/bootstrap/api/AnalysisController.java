package com.contractguard.bootstrap.api;

import com.contractguard.application.NotFoundException;
import com.contractguard.application.github.AnalysisRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analyses")
@Tag(name = "Análisis")
class AnalysisController {

    private final AnalysisRepository analyses;

    AnalysisController(AnalysisRepository analyses) {
        this.analyses = analyses;
    }

    @GetMapping("/{id}")
    AnalysisRepository.Analysis get(@PathVariable UUID id) {
        return analyses.find(id).orElseThrow(() -> new NotFoundException("No existe el análisis " + id));
    }
}
