CREATE TABLE contractguard.github_connection (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name        text NOT NULL CHECK (btrim(name) <> ''),
    api_url     text NOT NULL DEFAULT 'https://api.github.com' CHECK (api_url ~ '^https?://'),
    secret_ref  text NOT NULL CHECK (btrim(secret_ref) <> ''),
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_github_connection_name ON contractguard.github_connection (lower(name));
COMMENT ON COLUMN contractguard.github_connection.secret_ref IS
    'Nombre del secreto en AWS Secrets Manager. Nunca contiene el token ni el secreto del webhook.';

CREATE TABLE contractguard.project (
    id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name                  text NOT NULL CHECK (btrim(name) <> ''),
    description           text,
    github_connection_id  uuid REFERENCES contractguard.github_connection (id),
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_project_name ON contractguard.project (lower(name));
CREATE INDEX ix_project_github_connection ON contractguard.project (github_connection_id);

-- La relación es simétrica: se guarda una sola fila, con el identificador menor primero.
CREATE TABLE contractguard.project_relation (
    project_a_id  uuid NOT NULL REFERENCES contractguard.project (id),
    project_b_id  uuid NOT NULL REFERENCES contractguard.project (id),
    created_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (project_a_id, project_b_id),
    CONSTRAINT ck_project_relation_order CHECK (project_a_id < project_b_id)
);
CREATE INDEX ix_project_relation_b ON contractguard.project_relation (project_b_id);
