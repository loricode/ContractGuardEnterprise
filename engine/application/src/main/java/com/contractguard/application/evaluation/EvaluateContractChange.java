package com.contractguard.application.evaluation;

import com.contractguard.application.ConflictException;
import com.contractguard.application.NotFoundException;
import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.CompareContracts;
import com.contractguard.application.registry.ContractRevisionRepository;
import com.contractguard.application.registry.DependencyRepository;
import com.contractguard.application.registry.ServiceRepository;
import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.impact.DependencyGraph;
import com.contractguard.domain.risk.ChangeEvaluation;
import com.contractguard.domain.risk.ChangeEvaluator;
import java.util.UUID;

/** Anticipa la decisión para un contrato propuesto frente al vigente, sin guardar nada. */
public class EvaluateContractChange {

    private record Current(String contract, DependencyGraph graph) {
    }

    private final ServiceRepository services;
    private final ContractRevisionRepository revisions;
    private final DependencyRepository dependencies;
    private final CompareContracts compareContracts;
    private final ChangeEvaluator evaluator;
    private final UnitOfWork unitOfWork;

    public EvaluateContractChange(ServiceRepository services, ContractRevisionRepository revisions,
                                  DependencyRepository dependencies, CompareContracts compareContracts,
                                  ChangeEvaluator evaluator, UnitOfWork unitOfWork) {
        this.services = services;
        this.revisions = revisions;
        this.dependencies = dependencies;
        this.compareContracts = compareContracts;
        this.evaluator = evaluator;
        this.unitOfWork = unitOfWork;
    }

    public ChangeEvaluation evaluate(UUID serviceId, String proposedContract) {
        var current = unitOfWork.execute(() -> {
            var service = services.find(serviceId).orElseThrow(
                    () -> new NotFoundException("No existe el servicio " + serviceId));
            var revision = revisions.findCurrent(serviceId).orElseThrow(
                    () -> new ConflictException(service.name() + " todavía no tiene un contrato publicado"));
            return new Current(revision.content(), loadGraph());
        });
        var comparison = compareContracts.compare(current.contract(), proposedContract);
        return evaluator.evaluate(serviceId, comparison, current.graph());
    }

    /** Evalúa dos contratos ya leídos con los consumidores registrados en este momento. */
    public ChangeEvaluation evaluate(UUID serviceId, ApiContract base, ApiContract head) {
        var graph = unitOfWork.execute(this::loadGraph);
        return evaluator.evaluate(serviceId, compareContracts.compare(base, head), graph);
    }

    private DependencyGraph loadGraph() {
        // Primero las dependencias: así todos sus servicios están ya en la lista que se lee después.
        var uses = dependencies.findAll();
        return new DependencyGraph(services.findAllNodes(), uses);
    }
}
