-- Motivo por el que un análisis no produjo una decisión: contrato no válido o fallo.
ALTER TABLE contractguard.analysis ADD COLUMN error text;
ALTER TABLE contractguard.analysis ADD CONSTRAINT ck_analysis_error CHECK (
    (error IS NOT NULL) = (status IN ('INVALID_CONTRACT', 'FAILED')));

-- Última fusión registrada de cada servicio. GitHub puede repetir o desordenar las entregas:
-- una fusión anterior no debe volver a poner en vigor un contrato superado.
CREATE TABLE contractguard.last_merge (
    service_id  uuid PRIMARY KEY REFERENCES contractguard.service (id),
    commit_sha  text NOT NULL CHECK (commit_sha ~ '^([0-9a-f]{40}|[0-9a-f]{64})$'),
    merged_at   timestamptz NOT NULL
);
GRANT SELECT, INSERT, UPDATE ON contractguard.last_merge TO contractguard_app;
