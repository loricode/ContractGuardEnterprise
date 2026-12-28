package com.contractguard.application.github;

import com.contractguard.application.UnitOfWork;
import com.contractguard.application.registry.GithubConnectionRepository;
import java.time.Duration;

/** Envía a GitHub las publicaciones pendientes. Enviar dos veces la misma no tiene efectos adicionales. */
public class PublishPendingResults {

    /** Con las esperas crecientes equivale a más de un día de reintentos. */
    private static final int MAX_ATTEMPTS = 160;
    private static final Duration MAX_DELAY = Duration.ofMinutes(10);

    private final PublicationQueue queue;
    private final GithubConnectionRepository connections;
    private final PullRequestGateway gateway;
    private final UnitOfWork unitOfWork;

    public PublishPendingResults(PublicationQueue queue, GithubConnectionRepository connections,
                                 PullRequestGateway gateway, UnitOfWork unitOfWork) {
        this.queue = queue;
        this.connections = connections;
        this.gateway = gateway;
        this.unitOfWork = unitOfWork;
    }

    public void publishAll() {
        while (unitOfWork.execute(this::publishNext)) {
            // cada publicación usa su propia transacción
        }
    }

    private boolean publishNext() {
        var next = queue.takeNext();
        next.ifPresent(this::publish);
        return next.isPresent();
    }

    private void publish(PublicationQueue.Pending pending) {
        try {
            if (send(pending.publication())) {
                queue.markSent(pending.id());
            } else {
                queue.discard(pending.id(), "El Pull Request ya tiene un commit más reciente");
            }
        } catch (RuntimeException exception) {
            // Cualquier fallo se aplaza: una publicación defectuosa no debe detener a las demás.
            if (pending.attempts() + 1 >= MAX_ATTEMPTS) {
                queue.discard(pending.id(), String.valueOf(exception.getMessage()));
            } else {
                queue.retryAfter(pending.id(), delayAfter(pending.attempts()),
                        String.valueOf(exception.getMessage()));
            }
        }
    }

    private boolean send(Publication publication) {
        var connection = connections.find(publication.connectionId()).orElseThrow();
        if (publication instanceof Publication.CommitStatus status) {
            gateway.publishStatus(connection, status);
            return true;
        }
        var comment = (Publication.Comment) publication;
        var current = gateway.currentHeadSha(connection, comment.repository(), comment.pullRequest());
        if (!current.equals(comment.headSha())) {
            return false;
        }
        gateway.publishComment(connection, comment);
        return true;
    }

    static Duration delayAfter(int attempts) {
        var delay = Duration.ofSeconds(2L << Math.min(attempts, 10));
        return delay.compareTo(MAX_DELAY) > 0 ? MAX_DELAY : delay;
    }
}
