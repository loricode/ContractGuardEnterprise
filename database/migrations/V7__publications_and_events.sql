-- Transactional outbox: se inserta en la misma transacción que el resultado del análisis.
CREATE TABLE contractguard.publication (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    analysis_id      uuid NOT NULL REFERENCES contractguard.analysis (id),
    kind             text NOT NULL CHECK (kind IN ('COMMIT_STATUS', 'PULL_REQUEST_COMMENT')),
    payload          jsonb NOT NULL,
    status           text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'DISCARDED')),
    attempts         integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at  timestamptz NOT NULL DEFAULT now(),
    last_error       text,
    created_at       timestamptz NOT NULL DEFAULT now(),
    sent_at          timestamptz,
    UNIQUE (analysis_id, kind),
    CONSTRAINT ck_publication_sent_at CHECK ((status = 'SENT') = (sent_at IS NOT NULL))
);
CREATE INDEX ix_publication_pending ON contractguard.publication (next_attempt_at) WHERE status = 'PENDING';

-- Eventos ignorados o fallidos, para diagnóstico. Sin clave foránea: la conexión puede no existir.
CREATE TABLE contractguard.webhook_event (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    delivery_id    text NOT NULL,
    connection_id  uuid,
    repository     text,
    outcome        text NOT NULL CHECK (outcome IN ('IGNORED', 'FAILED')),
    reason         text NOT NULL,
    message        jsonb NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (delivery_id, outcome)
);
CREATE INDEX ix_webhook_event_created ON contractguard.webhook_event (created_at DESC);
