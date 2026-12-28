-- La revisión vigente de un servicio es la de mayor número.
CREATE TABLE contractguard.contract_revision (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    service_id        uuid NOT NULL REFERENCES contractguard.service (id),
    revision_number   integer NOT NULL CHECK (revision_number > 0),
    declared_version  text NOT NULL,
    content           text NOT NULL CHECK (octet_length(content) BETWEEN 1 AND 1048576),
    content_hash      text NOT NULL CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    commit_sha        text CHECK (commit_sha ~ '^([0-9a-f]{40}|[0-9a-f]{64})$'),
    created_at        timestamptz NOT NULL DEFAULT now(),
    UNIQUE (service_id, revision_number)
);

CREATE FUNCTION contractguard.reject_contract_revision_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Las revisiones de contrato son inmutables' USING ERRCODE = 'integrity_constraint_violation';
END
$$;

CREATE TRIGGER trg_contract_revision_immutable
    BEFORE UPDATE OR DELETE ON contractguard.contract_revision
    FOR EACH ROW EXECUTE FUNCTION contractguard.reject_contract_revision_change();
