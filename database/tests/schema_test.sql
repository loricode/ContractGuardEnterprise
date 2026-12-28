-- Cada comprobación intenta una operación que el esquema debe rechazar, o verifica una que debe aceptar.
\set ON_ERROR_STOP on
\o /dev/null
SET search_path = contractguard;

CREATE FUNCTION pg_temp.expect_error(label text, expected_state text, statement text) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE actual text := 'ninguno';
BEGIN
    BEGIN
        EXECUTE statement;
    EXCEPTION WHEN OTHERS THEN
        actual := SQLSTATE;
    END;
    IF actual <> expected_state THEN
        RAISE EXCEPTION 'FALLO: % (esperado %, obtenido %)', label, expected_state, actual;
    END IF;
    RAISE NOTICE 'ok - %', label;
END
$$;

INSERT INTO github_connection (id, name, secret_ref) VALUES
    ('00000000-0000-0000-0000-0000000000c1', 'principal', 'contractguard/github/principal');
INSERT INTO project (id, name, github_connection_id) VALUES
    ('00000000-0000-0000-0000-000000000001', 'Ventas', '00000000-0000-0000-0000-0000000000c1'),
    ('00000000-0000-0000-0000-000000000002', 'Facturación', '00000000-0000-0000-0000-0000000000c1');
INSERT INTO project_relation VALUES
    ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000002');
INSERT INTO service (id, project_id, name, owner_team, criticality, repository, contract_path) VALUES
    ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000001', 'customer-api', 'clientes', 'HIGH', 'demo/customer-api', 'openapi.yaml'),
    ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000002', 'billing-service', 'pagos', 'CRITICAL', NULL, NULL);
INSERT INTO contract_revision (service_id, revision_number, declared_version, content, content_hash) VALUES
    ('00000000-0000-0000-0000-000000000011', 1, '1.0.0', 'openapi: 3.0.3', repeat('a', 64));
INSERT INTO dependency (consumer_id, provider_id, http_method, path, normalized_path, fields) VALUES
    ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000011', 'GET', '/customers/{id}', '/customers/{}', '{response.email}');
INSERT INTO analysis (id, service_id, pull_request_number, base_sha, head_sha) VALUES
    ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-000000000011', 7, repeat('1', 40), repeat('2', 40));

DO $$
BEGIN
    IF (SELECT status FROM service WHERE name = 'customer-api') <> 'ACTIVE' THEN
        RAISE EXCEPTION 'FALLO: el estado predeterminado debe ser ACTIVE';
    END IF;
    RAISE NOTICE 'ok - un servicio sin estado queda en funcionamiento';
END
$$;

SELECT pg_temp.expect_error('nombre de servicio duplicado sin distinguir mayúsculas', '23505',
    $q$INSERT INTO service (project_id, name, owner_team, criticality) VALUES ('00000000-0000-0000-0000-000000000001', 'Customer-API', 'x', 'LOW')$q$);
SELECT pg_temp.expect_error('repositorio asociado a otro servicio', '23505',
    $q$INSERT INTO service (project_id, name, owner_team, criticality, repository, contract_path) VALUES ('00000000-0000-0000-0000-000000000001', 'otro', 'x', 'LOW', 'Demo/Customer-API', 'a.yaml')$q$);
SELECT pg_temp.expect_error('repositorio sin ruta de contrato', '23514',
    $q$INSERT INTO service (project_id, name, owner_team, criticality, repository) VALUES ('00000000-0000-0000-0000-000000000001', 'otro', 'x', 'LOW', 'demo/otro')$q$);
SELECT pg_temp.expect_error('criticidad desconocida', '23514',
    $q$INSERT INTO service (project_id, name, owner_team, criticality) VALUES ('00000000-0000-0000-0000-000000000001', 'otro', 'x', 'URGENT')$q$);
SELECT pg_temp.expect_error('relación de proyectos invertida', '23514',
    $q$INSERT INTO project_relation VALUES ('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001')$q$);
SELECT pg_temp.expect_error('modificar una revisión de contrato', '23000',
    $q$UPDATE contract_revision SET content = 'otro'$q$);
SELECT pg_temp.expect_error('eliminar una revisión de contrato', '23000',
    $q$DELETE FROM contract_revision$q$);
SELECT pg_temp.expect_error('contrato mayor de 1 MB', '23514',
    $q$INSERT INTO contract_revision (service_id, revision_number, declared_version, content, content_hash) VALUES ('00000000-0000-0000-0000-000000000011', 2, '2', repeat('x', 1048577), repeat('b', 64))$q$);
SELECT pg_temp.expect_error('servicio que depende de sí mismo', '23514',
    $q$INSERT INTO dependency (consumer_id, provider_id, http_method, path, normalized_path) VALUES ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000011', 'GET', '/a', '/a')$q$);
SELECT pg_temp.expect_error('misma operación con otro nombre de parámetro', '23505',
    $q$INSERT INTO dependency (consumer_id, provider_id, http_method, path, normalized_path) VALUES ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000011', 'GET', '/customers/{customerId}', '/customers/{}')$q$);
SELECT pg_temp.expect_error('análisis duplicado del mismo cambio', '23505',
    $q$INSERT INTO analysis (service_id, pull_request_number, base_sha, head_sha) VALUES ('00000000-0000-0000-0000-000000000011', 7, repeat('1', 40), repeat('2', 40))$q$);
SELECT pg_temp.expect_error('análisis completado sin resultado', '23514',
    $q$UPDATE analysis SET status = 'COMPLETED'$q$);
SELECT pg_temp.expect_error('nivel de riesgo que no corresponde a la puntuación', '23514',
    $q$UPDATE analysis SET status = 'COMPLETED', decision = 'BLOCKED', risk_score = 75, risk_level = 'HIGH', has_breaking = true, result = '{}', completed_at = now()$q$);

UPDATE analysis SET status = 'COMPLETED', decision = 'BLOCKED', risk_score = 75, risk_level = 'CRITICAL',
    has_breaking = true, result = '{}', completed_at = now();
INSERT INTO publication (analysis_id, kind, payload) VALUES ('00000000-0000-0000-0000-0000000000a1', 'COMMIT_STATUS', '{}');
SELECT pg_temp.expect_error('publicación enviada sin fecha', '23514', $q$UPDATE publication SET status = 'SENT'$q$);

SET ROLE contractguard_app;
SELECT count(*) AS servicios_visibles_para_la_aplicacion FROM service;
SELECT pg_temp.expect_error('la aplicación no puede crear tablas', '42501', $q$CREATE TABLE contractguard.extra (id int)$q$);
SELECT pg_temp.expect_error('la aplicación no puede borrar análisis', '42501', $q$DELETE FROM contractguard.analysis$q$);
SELECT pg_temp.expect_error('la aplicación no puede modificar revisiones', '42501', $q$UPDATE contractguard.contract_revision SET content = 'x'$q$);
RESET ROLE;
