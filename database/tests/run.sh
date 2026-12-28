#!/bin/sh
# Aplica las migraciones en un PostgreSQL efímero y comprueba las restricciones.
set -eu
export PGDATA=/tmp/pgdata PGHOST=/tmp PGUSER=postgres
initdb -A trust -E UTF8 --locale=C >/dev/null
pg_ctl -s -w -o "-c listen_addresses='' -k /tmp -c fsync=off" -l /tmp/postgres.log start || { cat /tmp/postgres.log; exit 1; }
trap 'pg_ctl -s -m immediate stop' EXIT
createdb contractguard
ls /database/migrations/V*.sql | sort -V | while read -r file; do
    echo "migración $(basename "$file")"
    psql -X -q -1 -v ON_ERROR_STOP=1 -d contractguard -f "$file"
done
psql -X -q -At -d contractguard -f /database/tests/schema_test.sql 2>&1 | sed 's/^psql:.*NOTICE:  //' > /tmp/result.log || true
cat /tmp/result.log
# La última comprobación confirma que el script llegó al final.
grep -q 'ok - la aplicación no puede modificar revisiones' /tmp/result.log
