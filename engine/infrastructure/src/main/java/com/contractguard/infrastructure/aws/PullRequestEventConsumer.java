package com.contractguard.infrastructure.aws;

import com.contractguard.application.github.AnalyzePullRequest;
import com.contractguard.application.github.PullRequestEvent;
import com.contractguard.infrastructure.persistence.JdbcEventLog;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lee la cola de eventos y la de fallidos. Un mensaje solo se borra cuando se procesó: ante un fallo reaparece
 * tras una espera creciente y, agotados los intentos, SQS lo mueve a la cola de fallidos.
 */
@Component
@ConditionalOnExpression("'${contractguard.events.queue:}' != ''")
class PullRequestEventConsumer implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(PullRequestEventConsumer.class);
    private static final int WORKERS = 2;
    private static final int LONG_POLL_SECONDS = 10;
    private static final int MAX_RETRY_SECONDS = 270;

    private interface Handler {
        void handle(PullRequestEvent event);
    }

    private final SqsClient sqs;
    private final AnalyzePullRequest analyzePullRequest;
    private final JdbcEventLog eventLog;
    private final JsonMapper json;
    private final String queue;
    private final String deadLetterQueue;
    private volatile boolean running;
    private ExecutorService executor;

    PullRequestEventConsumer(SqsClient sqs, AnalyzePullRequest analyzePullRequest, JdbcEventLog eventLog,
                             JsonMapper json, @Value("${contractguard.events.queue}") String queue,
                             @Value("${contractguard.events.dead-letter-queue}") String deadLetterQueue) {
        this.sqs = sqs;
        this.analyzePullRequest = analyzePullRequest;
        this.eventLog = eventLog;
        this.json = json;
        this.queue = queue;
        this.deadLetterQueue = deadLetterQueue;
    }

    @Override
    public void start() {
        running = true;
        executor = Executors.newFixedThreadPool(WORKERS + 1);
        for (int i = 0; i < WORKERS; i++) {
            executor.submit(() -> consume(queue, analyzePullRequest::handle));
        }
        executor.submit(() -> consume(deadLetterQueue, analyzePullRequest::giveUp));
    }

    @Override
    public void stop() {
        running = false;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(LONG_POLL_SECONDS + 5L, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void consume(String name, Handler handler) {
        String url = null;
        while (running) {
            try {
                if (url == null) {
                    url = sqs.getQueueUrl(request -> request.queueName(name)).queueUrl();
                }
                var queueUrl = url;
                // De uno en uno: en una cola FIFO, el siguiente del mismo repositorio espera a que este termine.
                sqs.receiveMessage(request -> request.queueUrl(queueUrl).maxNumberOfMessages(1)
                                .waitTimeSeconds(LONG_POLL_SECONDS)
                                .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT))
                        .messages().forEach(message -> process(queueUrl, message, handler));
            } catch (RuntimeException exception) {
                LOG.warn("No se pudo leer la cola {}: {}", name, exception.getMessage());
                url = null;
                pause();
            }
        }
    }

    private void process(String queueUrl, Message message, Handler handler) {
        PullRequestEvent event;
        try {
            event = parse(message.body());
        } catch (JacksonException | NullPointerException exception) {
            LOG.error("Mensaje ilegible {}", message.messageId());
            eventLog.unreadable(message.messageId(), message.body(), "El mensaje no tiene el formato esperado");
            delete(queueUrl, message);
            return;
        }
        try {
            handler.handle(event);
            delete(queueUrl, message);
        } catch (RuntimeException exception) {
            var attempt = Integer.parseInt(message.attributes()
                    .getOrDefault(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT, "1"));
            var delay = (int) Math.min(MAX_RETRY_SECONDS, 10 * Math.pow(3, attempt - 1.0));
            LOG.warn("Falló el evento {} de {}, intento {}; se reintentará en {} s",
                    event.deliveryId(), event.repository(), attempt, delay, exception);
            sqs.changeMessageVisibility(request -> request.queueUrl(queueUrl)
                    .receiptHandle(message.receiptHandle()).visibilityTimeout(delay));
        }
    }

    private PullRequestEvent parse(String body) {
        var event = json.readValue(body, PullRequestEvent.class);
        Objects.requireNonNull(event.deliveryId());
        Objects.requireNonNull(event.connectionId());
        Objects.requireNonNull(event.repository());
        Objects.requireNonNull(event.action());
        Objects.requireNonNull(event.baseSha());
        Objects.requireNonNull(event.headSha());
        Objects.requireNonNull(event.baseRef());
        Objects.requireNonNull(event.defaultBranch());
        return event;
    }

    private void delete(String queueUrl, Message message) {
        sqs.deleteMessage(request -> request.queueUrl(queueUrl).receiptHandle(message.receiptHandle()));
    }

    private void pause() {
        try {
            TimeUnit.SECONDS.sleep(5);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
