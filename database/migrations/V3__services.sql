CREATE TABLE contractguard.service (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id     uuid NOT NULL REFERENCES contractguard.project (id),
    name           text NOT NULL CHECK (btrim(name) <> ''),
    owner_team     text NOT NULL CHECK (btrim(owner_team) <> ''),
    criticality    text NOT NULL CHECK (criticality IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status         text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('DEVELOPMENT', 'ACTIVE', 'RETIRED')),
    repository     text CHECK (repository ~ '^[^/[:space:]]+/[^/[:space:]]+$'),
    contract_path  text CHECK (btrim(contract_path) <> ''),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_service_repository_and_path CHECK ((repository IS NULL) = (contract_path IS NULL))
);
CREATE UNIQUE INDEX ux_service_name ON contractguard.service (lower(name));
CREATE UNIQUE INDEX ux_service_repository ON contractguard.service (lower(repository));
CREATE INDEX ix_service_project ON contractguard.service (project_id);
COMMENT ON COLUMN contractguard.service.status IS
    'ACTIVE = en funcionamiento; un cambio incompatible que lo afecte bloquea el Pull Request.';
