package com.contractguard.infrastructure.persistence;

import com.contractguard.application.insight.AnalysisQueries;
import com.contractguard.application.insight.CompatibilitySummary;
import com.contractguard.domain.risk.GateResult;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAnalysisQueries implements AnalysisQueries {

    private static final int RISKIEST = 5;
    private static final String FROM_ANALYSIS = """
             from contractguard.analysis a join contractguard.service s on s.id = a.service_id
            """;
    private static final String IN_PERIOD = " where a.created_at >= :from and a.created_at < :to ";

    private final JdbcClient jdbc;

    JdbcAnalysisQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Summary> find(Filter filter) {
        var sql = new StringBuilder("select a.*, s.name, s.project_id").append(FROM_ANALYSIS).append(" where true ");
        var parameters = new HashMap<String, Object>();
        inProjects(sql, parameters, filter.projectIds());
        if (filter.serviceId() != null) {
            sql.append(" and a.service_id = :service");
            parameters.put("service", filter.serviceId());
        }
        if (filter.decision() != null) {
            sql.append(" and a.decision = :decision");
            parameters.put("decision", filter.decision().name());
        }
        if (filter.before() != null) {
            sql.append("""
                     and (a.created_at, a.id) <
                         (select last.created_at, last.id from contractguard.analysis last where last.id = :before)
                    """);
            parameters.put("before", filter.before());
        }
        sql.append(" order by a.created_at desc, a.id desc limit :limit");
        parameters.put("limit", filter.limit());
        return jdbc.sql(sql.toString()).params(parameters).query((row, index) -> summary(row)).list();
    }

    private static Summary summary(ResultSet row) throws SQLException {
        var decision = row.getString("decision");
        return new Summary(row.getObject("id", UUID.class), row.getObject("service_id", UUID.class),
                row.getString("name"), row.getObject("project_id", UUID.class), row.getInt("pull_request_number"),
                row.getString("head_sha"), row.getString("status"),
                decision == null ? null : GateResult.Decision.valueOf(decision),
                decision == null ? null : row.getInt("risk_score"), row.getString("risk_level"),
                row.getTimestamp("created_at").toInstant());
    }

    @Override
    public CompatibilitySummary summarize(List<UUID> projectIds, Instant from, Instant to) {
        var parameters = new HashMap<String, Object>();
        parameters.put("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC));
        parameters.put("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC));
        var condition = new StringBuilder(IN_PERIOD);
        inProjects(condition, parameters, projectIds);
        var source = FROM_ANALYSIS + condition;

        var weeks = jdbc.sql("""
                        with week as (
                            select generate_series(date_trunc('week', cast(:from as timestamptz) at time zone 'UTC'),
                                                   cast(:to as timestamptz) at time zone 'UTC',
                                                   interval '7 days') as start
                        ), decided as (
                            select date_trunc('week', a.created_at at time zone 'UTC') as start, a.has_breaking
                        """ + source + """
                             and a.decision is not null
                        )
                        select cast(week.start as date) as start, count(decided.start) as analyses,
                               count(*) filter (where decided.has_breaking) as with_breaking
                        from week left join decided on decided.start = week.start
                        group by week.start order by week.start
                        """)
                .params(parameters)
                .query((row, index) -> new CompatibilitySummary.Week(row.getObject("start", LocalDate.class),
                        row.getInt("analyses"), row.getInt("with_breaking"))).list();
        var riskiest = jdbc.sql("""
                        select * from (
                            select distinct on (s.id) s.id as service_id, s.name, a.id, a.risk_score, a.risk_level
                        """ + source + """
                             and a.risk_score > 0
                            order by s.id, a.risk_score desc, a.created_at desc
                        ) worst order by risk_score desc, lower(name) limit
                        """ + RISKIEST)
                .params(parameters)
                .query((row, index) -> new CompatibilitySummary.RiskyService(
                        row.getObject("service_id", UUID.class), row.getString("name"),
                        row.getObject("id", UUID.class), row.getInt("risk_score"), row.getString("risk_level"))).list();
        return jdbc.sql("""
                        select count(*) filter (where a.decision = 'PASSED') as passed,
                               count(*) filter (where a.decision = 'WARNING') as warning,
                               count(*) filter (where a.decision = 'BLOCKED') as blocked,
                               count(*) filter (where a.decision is null) as undecided,
                               count(*) filter (where a.has_breaking) as with_breaking
                        """ + source)
                .params(parameters)
                .query((row, index) -> {
                    var passed = row.getInt("passed");
                    var warning = row.getInt("warning");
                    var blocked = row.getInt("blocked");
                    return new CompatibilitySummary(from, to, passed, warning, blocked, row.getInt("undecided"),
                            CompatibilitySummary.percentage(passed + warning + blocked, row.getInt("with_breaking")),
                            weeks, riskiest);
                }).single();
    }

    private static void inProjects(StringBuilder sql, HashMap<String, Object> parameters, List<UUID> projectIds) {
        if (!projectIds.isEmpty()) {
            sql.append(" and s.project_id in (:projects) ");
            parameters.put("projects", projectIds);
        }
    }
}
