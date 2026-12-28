package com.contractguard.application.github;

import java.util.UUID;

/** Resultado pendiente de enviar a GitHub. */
public sealed interface Publication {

    UUID connectionId();

    record CommitStatus(UUID connectionId, String repository, String sha, State state, String description,
                        String targetUrl) implements Publication {

        public enum State {
            PENDING, SUCCESS, FAILURE, ERROR
        }
    }

    record Comment(UUID connectionId, String repository, int pullRequest, String headSha, String body)
            implements Publication {
    }
}
