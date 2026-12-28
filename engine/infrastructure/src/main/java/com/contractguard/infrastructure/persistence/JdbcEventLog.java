package com.contractguard.infrastructure.persistence;

import com.contractguard.application.github.EventLog;
import com.contractguard.application.github.PullRequestEvent;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class JdbcEventLog implements EventLog {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcEventLog(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void ignored(PullRequestEvent event, String reason) {
        save(event, "IGNORED", reason);
    }

    @Override
    public void failed(PullRequestEvent event, String reason) {
        save(event, "FAILED", reason);
    }

    /** Mensaje que ni siquiera puede interpretarse. */
    public void unreadable(String messageId, String body, String reason) {
        insert(messageId, null, null, "FAILED", reason, json.writeValueAsString(Map.of("body", body)));
    }

    private void save(PullRequestEvent event, String outcome, String reason) {
        insert(event.deliveryId(), event.connectionId(), event.repository(), outcome, reason,
                json.writeValueAsString(event));
    }

    private void insert(String deliveryId, Object connectionId, String repository, String outcome, String reason,
                        String message) {
        jdbc.sql("""
                        insert into contractguard.webhook_event
                            (delivery_id, connection_id, repository, outcome, reason, message)
                        values (:delivery, cast(:connection as uuid), :repository, :outcome, :reason,
                                cast(:message as jsonb))
                        on conflict (delivery_id, outcome) do nothing
                        """)
                .param("delivery", deliveryId)
                .param("connection", connectionId == null ? null : connectionId.toString())
                .param("repository", repository).param("outcome", outcome).param("reason", reason)
                .param("message", JdbcAnalysisRepository.withoutNulCharacters(message)).update();
    }
}
