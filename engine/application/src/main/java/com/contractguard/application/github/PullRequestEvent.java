package com.contractguard.application.github;

import java.time.Instant;
import java.util.UUID;

/**
 * Evento ya autenticado y normalizado por la Lambda.
 *
 * @param mergeSha commit de fusión, o {@code null} si no se ha fusionado; igual que {@code mergedAt}
 */
public record PullRequestEvent(
        String deliveryId, UUID connectionId, String repository, int pullRequest, Action action,
        String baseSha, String headSha, String mergeSha, Instant mergedAt, String baseRef, String defaultBranch) {

    public enum Action {
        OPENED, REOPENED, SYNCHRONIZE, CLOSED
    }

    boolean isMergedIntoDefaultBranch() {
        return action == Action.CLOSED && mergeSha != null && mergedAt != null && baseRef.equals(defaultBranch);
    }
}
