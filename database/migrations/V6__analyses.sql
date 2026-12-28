CREATE TABLE contractguard.analysis (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    service_id           uuid NOT NULL REFERENCES contractguard.service (id),
    pull_request_number  integer NOT NULL CHECK (pull_request_number > 0),
    base_sha             text NOT NULL CHECK (base_sha ~ '^([0-9a-f]{40}|[0-9a-f]{64})$'),
    head_sha             text NOT NULL CHECK (head_sha ~ '^([0-9a-f]{40}|[0-9a-f]{64})$'),
    status               text NOT NULL DEFAULT 'PENDING'
                         CHECK (status IN ('PENDING', 'COMPLETED', 'INVALID_CONTRACT', 'FAILED')),
    decision             text CHECK (decision IN ('PASSED', 'WARNING', 'BLOCKED')),
    risk_score           smallint CHECK (risk_score BETWEEN 0 AND 100),
    risk_level           text,
    has_breaking         boolean,
    result               jsonb CHECK (jsonb_typeof(result) = 'object'),
    created_at           timestamptz NOT NULL DEFAULT now(),
    completed_at         timestamptz,
    -- Evita analizar dos veces el mismo cambio cuando SQS o GitHub repiten la entrega.
    CONSTRAINT ux_analysis_change UNIQUE (service_id, pull_request_number, base_sha, head_sha),
    CONSTRAINT ck_analysis_result_when_completed CHECK (
        CASE WHEN status = 'COMPLETED'
             THEN num_nulls(decision, risk_score, risk_level, has_breaking, result, completed_at) = 0
             ELSE num_nonnulls(decision, risk_score, risk_level, has_breaking) = 0
        END),
    CONSTRAINT ck_analysis_risk_level CHECK (
        risk_level IS NOT DISTINCT FROM CASE
            WHEN risk_score IS NULL THEN NULL
            WHEN risk_score < 25 THEN 'LOW'
            WHEN risk_score < 50 THEN 'MEDIUM'
            WHEN risk_score < 75 THEN 'HIGH'
            ELSE 'CRITICAL'
        END)
);
CREATE INDEX ix_analysis_service_created ON contractguard.analysis (service_id, created_at DESC);
CREATE INDEX ix_analysis_created ON contractguard.analysis (created_at DESC);
COMMENT ON COLUMN contractguard.analysis.result IS
    'Fotografía del resultado: cambios, consumidores con su estado, factores de riesgo y pruebas.';
