package com.contractguard.application.github;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Bandeja de salida transaccional. */
public interface PublicationQueue {

    record Pending(UUID id, Publication publication, int attempts) {
    }

    /** Sustituye la publicación anterior del mismo tipo para ese análisis. */
    void enqueue(UUID analysisId, Publication publication);

    /**
     * Toma la siguiente publicación vencida. Un solo proceso publica a la vez, hasta el fin de la transacción:
     * así dos análisis del mismo Pull Request no crean dos comentarios.
     */
    Optional<Pending> takeNext();

    void markSent(UUID id);

    void discard(UUID id, String reason);

    void retryAfter(UUID id, Duration delay, String error);
}
