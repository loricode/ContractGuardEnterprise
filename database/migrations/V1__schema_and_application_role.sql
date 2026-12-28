-- El motor se conecta con contractguard_app, que no puede modificar el esquema.
-- La contraseña se asigna fuera de las migraciones (init/01-application-role.sh en local).
CREATE SCHEMA IF NOT EXISTS contractguard;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'contractguard_app') THEN
        CREATE ROLE contractguard_app NOLOGIN;
    END IF;
END
$$;

GRANT USAGE ON SCHEMA contractguard TO contractguard_app;
