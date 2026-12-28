-- Permisos mínimos: sin DDL, sin TRUNCATE y sin modificar el historial de contratos.
GRANT SELECT, INSERT, UPDATE, DELETE ON
    contractguard.github_connection,
    contractguard.project,
    contractguard.project_relation,
    contractguard.service,
    contractguard.dependency
TO contractguard_app;

GRANT SELECT, INSERT, UPDATE ON contractguard.analysis, contractguard.publication TO contractguard_app;
GRANT SELECT, INSERT ON contractguard.contract_revision, contractguard.webhook_event TO contractguard_app;
