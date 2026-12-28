#!/bin/sh
# Solo se ejecuta la primera vez que se crea el volumen de PostgreSQL.
set -eu
: "${CONTRACTGUARD_DB_APP_PASSWORD:?Falta CONTRACTGUARD_DB_APP_PASSWORD}"
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" <<'SQL'
\getenv app_password CONTRACTGUARD_DB_APP_PASSWORD
CREATE ROLE contractguard_app LOGIN PASSWORD :'app_password';
SQL
