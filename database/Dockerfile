# syntax=docker/dockerfile:1
FROM postgres:17-alpine AS test
COPY migrations /database/migrations
COPY tests /database/tests
USER postgres
ENTRYPOINT []
CMD ["sh", "/database/tests/run.sh"]

FROM flyway/flyway:12.11.0 AS migrator
COPY migrations /flyway/migrations
# Esquema explícito: si depende del search_path, el historial cambia de sitio cuando
# el usuario se llama igual que el esquema y la segunda ejecución falla.
ENV FLYWAY_LOCATIONS=filesystem:/flyway/migrations \
    FLYWAY_DEFAULT_SCHEMA=contractguard
CMD ["migrate"]
