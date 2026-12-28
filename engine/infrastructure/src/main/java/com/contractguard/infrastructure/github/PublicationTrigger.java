package com.contractguard.infrastructure.github;

import com.contractguard.application.github.AnalysisEvents;
import com.contractguard.application.github.PublishPendingResults;
import java.time.Instant;
import java.util.UUID;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Publica en cuanto termina un análisis; la revisión periódica recupera lo que quedó pendiente. */
@Component
class PublicationTrigger implements AnalysisEvents {

    private final PublishPendingResults publisher;
    private final TaskScheduler scheduler;

    PublicationTrigger(PublishPendingResults publisher, TaskScheduler scheduler) {
        this.publisher = publisher;
        this.scheduler = scheduler;
    }

    @Override
    public void analysisFinished(UUID analysisId) {
        scheduler.schedule(publisher::publishAll, Instant.now());
    }

    @Scheduled(fixedDelay = 3000)
    void publishPending() {
        publisher.publishAll();
    }
}
