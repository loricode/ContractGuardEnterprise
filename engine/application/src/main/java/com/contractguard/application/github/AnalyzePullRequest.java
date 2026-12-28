package com.contractguard.application.github;

import com.contractguard.application.UnitOfWork;
import com.contractguard.application.contract.ContractReader;
import com.contractguard.application.contract.InvalidContractException;
import com.contractguard.application.evaluation.EvaluateContractChange;
import com.contractguard.application.evaluation.EvaluationReport;
import com.contractguard.application.github.AnalysisRepository.Status;
import com.contractguard.application.github.Publication.CommitStatus.State;
import com.contractguard.application.registry.ContractRegistry;
import com.contractguard.application.registry.GithubConnectionRepository;
import com.contractguard.application.registry.ProjectRepository;
import com.contractguard.application.registry.ServiceRepository;
import com.contractguard.domain.analysis.ContractTooComplexException;
import com.contractguard.domain.contract.ApiContract;
import com.contractguard.domain.registry.GithubConnection;
import com.contractguard.domain.registry.RegisteredService;
import com.contractguard.domain.risk.GateResult;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Procesa los eventos de Pull Request. Repetir un evento no repite su resultado. */
public class AnalyzePullRequest {

    /** Límite de GitHub para la descripción de un estado. */
    private static final int MAX_DESCRIPTION = 140;

    private record Target(GithubConnection connection, RegisteredService service) {
    }

    private final GithubConnectionRepository connections;
    private final ProjectRepository projects;
    private final ServiceRepository services;
    private final AnalysisRepository analyses;
    private final PublicationQueue publications;
    private final EventLog eventLog;
    private final PullRequestGateway gateway;
    private final ContractReader reader;
    private final EvaluateContractChange evaluation;
    private final ContractRegistry contracts;
    private final AnalysisEvents events;
    private final UnitOfWork unitOfWork;
    private final String dashboardUrl;

    public AnalyzePullRequest(
            GithubConnectionRepository connections, ProjectRepository projects, ServiceRepository services,
            AnalysisRepository analyses, PublicationQueue publications,
            EventLog eventLog, PullRequestGateway gateway, ContractReader reader, EvaluateContractChange evaluation,
            ContractRegistry contracts, AnalysisEvents events, UnitOfWork unitOfWork, String dashboardUrl) {
        this.connections = connections;
        this.projects = projects;
        this.services = services;
        this.analyses = analyses;
        this.publications = publications;
        this.eventLog = eventLog;
        this.gateway = gateway;
        this.reader = reader;
        this.evaluation = evaluation;
        this.contracts = contracts;
        this.events = events;
        this.unitOfWork = unitOfWork;
        this.dashboardUrl = dashboardUrl.replaceAll("/+$", "");
    }

    public void handle(PullRequestEvent event) {
        findTarget(event, true).ifPresent(target -> {
            if (event.action() != PullRequestEvent.Action.CLOSED) {
                analyze(event, target);
            } else if (event.isMergedIntoDefaultBranch()) {
                registerMerged(event, target);
            }
        });
    }

    /** El evento agotó sus reintentos: el commit queda en error, nunca aprobado. */
    public void giveUp(PullRequestEvent event) {
        var reason = "No se pudo completar tras varios intentos";
        unitOfWork.execute(() -> {
            eventLog.failed(event, reason);
            return null;
        });
        if (event.action() != PullRequestEvent.Action.CLOSED) {
            findTarget(event, false).ifPresent(target -> {
                var analysis = start(event, target);
                if (!analysis.status().isFinal()) {
                    finishWithError(analysis.id(), target, event, reason);
                }
            });
        }
    }

    private Optional<Target> findTarget(PullRequestEvent event, boolean logIgnored) {
        return unitOfWork.execute(() -> {
            var connection = connections.find(event.connectionId());
            var service = services.findByRepository(event.repository());
            String reason = null;
            if (connection.isEmpty()) {
                reason = "La conexión no existe";
            } else if (service.isEmpty()) {
                reason = "El repositorio no está registrado";
            } else if (!event.connectionId().equals(
                    projects.find(service.get().projectId()).orElseThrow().githubConnectionId())) {
                reason = "El proyecto del repositorio no usa esta conexión";
            }
            if (reason != null) {
                if (logIgnored) {
                    eventLog.ignored(event, reason);
                }
                return Optional.<Target>empty();
            }
            return Optional.of(new Target(connection.get(), service.get()));
        });
    }

    private AnalysisRepository.Reference start(PullRequestEvent event, Target target) {
        return unitOfWork.execute(() -> analyses.findOrCreate(
                target.service().id(), event.pullRequest(), event.baseSha(), event.headSha()));
    }

    private void analyze(PullRequestEvent event, Target target) {
        var analysis = start(event, target);
        if (analysis.status().isFinal()) {
            return;
        }
        var id = analysis.id();
        gateway.publishStatus(target.connection(),
                status(target, event, id, State.PENDING, "Analizando el contrato"));
        try {
            var base = readContract(target, event.baseSha());
            var head = readContract(target, event.headSha());
            if (base.isEmpty() && head.isEmpty()) {
                finishWithError(id, target, event, "No se encontró " + target.service().contractPath()
                        + " en ninguno de los dos commits; revisa la ruta registrada y los permisos del token");
                return;
            }
            var report = evaluate(target.service().id(), base, head);
            finish(id, target, event, report);
        } catch (InvalidHeadException exception) {
            finishAsInvalid(id, target, event, exception.errors);
        } catch (InvalidContractException exception) {
            finishWithError(id, target, event, "El contrato del commit base no es válido");
        } catch (ContractTooComplexException exception) {
            finishWithError(id, target, event, exception.getMessage());
        }
    }

    private Optional<String> readContract(Target target, String sha) {
        var service = target.service();
        return gateway.readFile(target.connection(), service.repository(), service.contractPath(), sha);
    }

    private static final class InvalidHeadException extends RuntimeException {
        private final transient List<String> errors;

        private InvalidHeadException(List<String> errors) {
            this.errors = errors;
        }
    }

    private EvaluationReport evaluate(UUID serviceId, Optional<String> base, Optional<String> head) {
        if (base.equals(head)) {
            return passed("No hay cambios de contrato");
        }
        var proposed = head.map(this::readHead);
        if (base.isEmpty()) {
            return passed("Es un contrato nuevo: no puede romper a ningún consumidor");
        }
        var current = reader.read(base.get());
        var deleted = new ApiContract(current.version(), Map.of(), Map.of());
        return EvaluationReport.of(evaluation.evaluate(serviceId, current, proposed.orElse(deleted)));
    }

    private ApiContract readHead(String content) {
        try {
            return reader.read(content);
        } catch (InvalidContractException exception) {
            throw new InvalidHeadException(exception.errors());
        }
    }

    private static EvaluationReport passed(String reason) {
        return EvaluationReport.unchanged(new GateResult(GateResult.Decision.PASSED, List.of(reason)));
    }

    private void finish(UUID id, Target target, PullRequestEvent event, EvaluationReport report) {
        var blocked = report.decision() == GateResult.Decision.BLOCKED;
        var description = switch (report.decision()) {
            case PASSED -> report.reasons().get(0);
            case WARNING -> "Aprobado con advertencias. Riesgo " + report.risk().score() + "/100";
            case BLOCKED -> "Bloqueado: afecta a servicios en funcionamiento. Riesgo "
                    + report.risk().score() + "/100";
        };
        save(id, () -> analyses.complete(id, report),
                status(target, event, id, blocked ? State.FAILURE : State.SUCCESS, description),
                comment(target, event, CommentRenderer.render(report, event.headSha(), url(id))));
    }

    private void finishAsInvalid(UUID id, Target target, PullRequestEvent event, List<String> errors) {
        save(id, () -> analyses.fail(id, Status.INVALID_CONTRACT, String.join("\n", errors)),
                status(target, event, id, State.FAILURE, "El contrato propuesto no es válido"),
                comment(target, event, CommentRenderer.renderErrors("contrato no válido", errors, event.headSha(), url(id))));
    }

    private void finishWithError(UUID id, Target target, PullRequestEvent event, String error) {
        save(id, () -> analyses.fail(id, Status.FAILED, error),
                status(target, event, id, State.ERROR, "Análisis no completado: " + error),
                comment(target, event, CommentRenderer.renderErrors(
                        "análisis no completado", List.of(error), event.headSha(), url(id))));
    }

    /** El resultado y sus publicaciones se guardan juntos: no puede existir uno sin las otras. */
    private void save(UUID id, BooleanSupplier result, Publication... results) {
        var saved = unitOfWork.execute(() -> {
            if (!result.getAsBoolean()) {
                return false;
            }
            for (var publication : results) {
                publications.enqueue(id, publication);
            }
            return true;
        });
        if (saved) {
            events.analysisFinished(id);
        }
    }

    private Publication.CommitStatus status(
            Target target, PullRequestEvent event, UUID analysisId, State state, String description) {
        var text = description.length() <= MAX_DESCRIPTION
                ? description : description.substring(0, MAX_DESCRIPTION - 1) + "…";
        return new Publication.CommitStatus(target.connection().id(), target.service().repository(),
                event.headSha(), state, text, url(analysisId));
    }

    private static Publication.Comment comment(Target target, PullRequestEvent event, String body) {
        return new Publication.Comment(target.connection().id(), target.service().repository(),
                event.pullRequest(), event.headSha(), body);
    }

    private String url(UUID analysisId) {
        return dashboardUrl + "/analyses/" + analysisId;
    }

    private void registerMerged(PullRequestEvent event, Target target) {
        var serviceId = target.service().id();
        var content = readContract(target, event.mergeSha());
        if (content.isEmpty()) {
            ignore(event, "El commit de fusión no contiene el contrato; se conserva la revisión vigente");
            return;
        }
        try {
            contracts.publishMerged(serviceId, content.get(), event.mergeSha(), event.mergedAt());
        } catch (InvalidContractException exception) {
            ignore(event, "El contrato fusionado no es válido; se conserva la revisión vigente");
        }
    }

    private void ignore(PullRequestEvent event, String reason) {
        unitOfWork.execute(() -> {
            eventLog.ignored(event, reason);
            return null;
        });
    }
}
