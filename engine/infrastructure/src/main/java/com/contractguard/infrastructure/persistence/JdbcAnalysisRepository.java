package com.contractguard.infrastructure.persistence;

import com.contractguard.application.evaluation.EvaluationReport;
import com.contractguard.application.github.AnalysisRepository;
import com.contractguard.domain.analysis.Severity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** SQL directo: usa ON CONFLICT y JSONB, que JPA no expresa. */
@Repository
class JdbcAnalysisRepository implements AnalysisRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcAnalysisRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Reference findOrCreate(UUID serviceId, int pullRequest, String baseSha, String headSha) {
        jdbc.sql("""
                        insert into contractguard.analysis (service_id, pull_request_number, base_sha, head_sha)
                        values (:service, :pr, :base, :head)
                        on conflict on constraint ux_analysis_change do nothing
                        """)
                .param("service", serviceId).param("pr", pullRequest)
                .param("base", baseSha).param("head", headSha).update();
        return jdbc.sql("""
                        select id, status from contractguard.analysis
                        where service_id = :service and pull_request_number = :pr
                          and base_sha = :base and head_sha = :head
                        """)
                .param("service", serviceId).param("pr", pullRequest)
                .param("base", baseSha).param("head", headSha)
                .query((row, index) -> new Reference(
                        row.getObject("id", UUID.class), Status.valueOf(row.getString("status")))).single();
    }

    @Override
    public boolean complete(UUID id, EvaluationReport report) {
        return jdbc.sql("""
                        update contractguard.analysis
                        set status = 'COMPLETED', error = null, decision = :decision, risk_score = :score,
                            risk_level = :level, has_breaking = :breaking, result = cast(:result as jsonb),
                            completed_at = now()
                        where id = :id and status in ('PENDING', 'FAILED')
                        """)
                .param("decision", report.decision().name()).param("score", report.risk().score())
                .param("level", report.risk().level().name())
                .param("breaking", report.comparison().severity() == Severity.BREAKING)
                .param("result", withoutNulCharacters(json.writeValueAsString(report))).param("id", id).update() == 1;
    }

    @Override
    public boolean fail(UUID id, Status status, String error) {
        return jdbc.sql("""
                        update contractguard.analysis set status = :status, error = :error, completed_at = now()
                        where id = :id and status in ('PENDING', 'FAILED')
                        """)
                .param("status", status.name()).param("error", error.replace("\0", "")).param("id", id).update() == 1;
    }

    @Override
    public Optional<Analysis> find(UUID id) {
        return jdbc.sql("""
                        select a.*, s.name as service_name
                        from contractguard.analysis a join contractguard.service s on s.id = a.service_id
                        where a.id = :id
                        """)
                .param("id", id).query((row, index) -> map(row)).optional();
    }

    private Analysis map(ResultSet row) throws SQLException {
        var result = row.getString("result");
        return new Analysis(row.getObject("id", UUID.class), row.getObject("service_id", UUID.class),
                row.getString("service_name"), row.getInt("pull_request_number"),
                row.getString("base_sha"), row.getString("head_sha"), Status.valueOf(row.getString("status")),
                result == null ? null : json.readValue(result, EvaluationReport.class), row.getString("error"),
                instant(row.getTimestamp("created_at")), instant(row.getTimestamp("completed_at")));
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    /** PostgreSQL no admite el carácter nulo en JSONB, y un contrato puede contenerlo escapado. */
    static String withoutNulCharacters(String document) {
        return document.replaceAll("(?<!\\\\)((?:\\\\\\\\)*)\\\\u0000", "$1");
    }
}
