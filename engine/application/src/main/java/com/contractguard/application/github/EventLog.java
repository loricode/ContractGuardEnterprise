package com.contractguard.application.github;

/** Eventos que no produjeron un análisis, para diagnóstico. */
public interface EventLog {

    void ignored(PullRequestEvent event, String reason);

    void failed(PullRequestEvent event, String reason);
}
