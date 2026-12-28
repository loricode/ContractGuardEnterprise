-- Una fila por operación del proveedor que usa el consumidor.
CREATE TABLE contractguard.dependency (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    consumer_id      uuid NOT NULL REFERENCES contractguard.service (id),
    provider_id      uuid NOT NULL REFERENCES contractguard.service (id),
    http_method      text NOT NULL
                     CHECK (http_method IN ('GET', 'PUT', 'POST', 'DELETE', 'OPTIONS', 'HEAD', 'PATCH', 'TRACE')),
    path             text NOT NULL CHECK (path LIKE '/%'),
    normalized_path  text NOT NULL CHECK (normalized_path LIKE '/%'),
    fields           text[] NOT NULL DEFAULT '{}' CHECK (array_position(fields, NULL) IS NULL),
    test_suite       text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_dependency_not_itself CHECK (consumer_id <> provider_id),
    UNIQUE (consumer_id, provider_id, http_method, normalized_path)
);
CREATE INDEX ix_dependency_provider ON contractguard.dependency (provider_id);
COMMENT ON COLUMN contractguard.dependency.normalized_path IS
    'Ruta con los parámetros sin nombre: /customers/{id} se guarda como /customers/{}.';
COMMENT ON COLUMN contractguard.dependency.fields IS
    'Campos usados, como request.<ruta> o response.<ruta>. Vacío = el consumidor no los declaró.';
