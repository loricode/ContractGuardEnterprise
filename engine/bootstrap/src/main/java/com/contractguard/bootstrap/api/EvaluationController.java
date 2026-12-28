package com.contractguard.bootstrap.api;

import com.contractguard.application.evaluation.EvaluateContractChange;
import com.contractguard.application.evaluation.EvaluationReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Evaluaciones")
class EvaluationController {

    record ProposedContract(@NotNull String content) {
    }

    private final EvaluateContractChange evaluateContractChange;

    EvaluationController(EvaluateContractChange evaluateContractChange) {
        this.evaluateContractChange = evaluateContractChange;
    }

    @PostMapping("/api/v1/services/{serviceId}/evaluations")
    @Operation(summary = "Anticipa la decisión para un contrato propuesto, sin guardar nada")
    EvaluationReport evaluate(@PathVariable UUID serviceId, @Valid @RequestBody ProposedContract request) {
        return EvaluationReport.of(evaluateContractChange.evaluate(serviceId, request.content()));
    }
}
