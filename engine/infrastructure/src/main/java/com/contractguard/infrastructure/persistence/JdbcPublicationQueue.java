package com.contractguard.infrastructure.persistence;

import com.contractguard.application.github.Publication;
import com.contractguard.application.github.PublicationQueue;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcPublicationQueue implements PublicationQueue {

    /** Identificador del bloqueo consultivo que comparten todas las instancias del motor. */
    private static final long PUBLISHER_LOCK = 7_301_944_128L;
    private static final String STATUS = "COMMIT_STATUS";
    private static final String COMMENT = "PULL_REQUEST_COMMENT";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcPublicationQueue(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void enqueue(UUID analysisId, Publication publication) {
        jdbc.sql("""
                        insert into contractguard.publication (analysis_id, kind, payload)
                        values (:analysis, :kind, cast(:payload as jsonb))
                        on conflict (analysis_id, kind) do update
                        set payload = excluded.payload, status = 'PENDING', attempts = 0,
                            next_attempt_at = now(), last_error = null, sent_at = null
                        """)
                .param("analysis", analysisId)
                .param("kind", publication instanceof Publication.CommitStatus ? STATUS : COMMENT)
                .param("payload", JdbcAnalysisRepository.withoutNulCharacters(json.writeValueAsString(publication)))
                .update();
    }

    /** Bloquea la fila: si llega un resultado nuevo mientras se envía el anterior, no se pierde. */
    @Override
    public Optional<Pending> takeNext() {
        var isPublisher = jdbc.sql("select pg_try_advisory_xact_lock(:lock)")
                .param("lock", PUBLISHER_LOCK).query(Boolean.class).single();
        if (!isPublisher) {
            return Optional.empty();
        }
        return jdbc.sql("""
                        select id, kind, payload, attempts from contractguard.publication
                        where status = 'PENDING' and next_attempt_at <= now()
                        order by next_attempt_at, kind limit 1
                        for update
                        """)
                .query((row, index) -> new Pending(row.getObject("id", UUID.class),
                        read(row.getString("kind"), row.getString("payload")),
                        row.getInt("attempts"))).optional();
    }

    private Publication read(String kind, String payload) {
        return kind.equals(STATUS)
                ? json.readValue(payload, Publication.CommitStatus.class)
                : json.readValue(payload, Publication.Comment.class);
    }

    @Override
    public void markSent(UUID id) {
        jdbc.sql("""
                        update contractguard.publication
                        set status = 'SENT', sent_at = now(), attempts = attempts + 1, last_error = null
                        where id = :id
                        """).param("id", id).update();
    }

    @Override
    public void discard(UUID id, String reason) {
        jdbc.sql("update contractguard.publication set status = 'DISCARDED', last_error = :reason where id = :id")
                .param("reason", reason).param("id", id).update();
    }

    @Override
    public void retryAfter(UUID id, Duration delay, String error) {
        jdbc.sql("""
                        update contractguard.publication
                        set attempts = attempts + 1, last_error = :error,
                            next_attempt_at = now() + make_interval(secs => :seconds)
                        where id = :id
                        """)
                .param("error", error).param("seconds", (double) delay.toSeconds()).param("id", id).update();
    }
}
