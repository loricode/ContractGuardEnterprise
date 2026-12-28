# Base de datos

Proyecto con todos los scripts de PostgreSQL 17 de ContractGuard. Es la única fuente del esquema; el motor no crea ni modifica tablas.

| Carpeta | Contenido |
|---|---|
| `migrations` | Migraciones Flyway, en orden |
| `init` | Creación del usuario de la aplicación en el PostgreSQL local |
| `tests` | Pruebas de las restricciones y permisos |

## Uso

Copia `.env.example` como `.env` en la raíz, completa las contraseñas y ejecuta:

```sh
docker compose up -d postgres
docker compose run --rm db-migrate            # aplica las migraciones
docker compose run --rm db-migrate info       # muestra su estado
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
node scripts/test.mjs database                # prueba el esquema en un PostgreSQL efímero
```

PostgreSQL no publica ningún puerto en el equipo.

## Tablas

```mermaid
erDiagram
  github_connection ||--o{ project : "conecta"
  project ||--o{ project_relation : "se relaciona"
  project ||--o{ service : "agrupa"
  service ||--o{ contract_revision : "publica"
  service ||--o{ dependency : "consume o provee"
  service ||--o{ analysis : "se analiza"
  analysis ||--o{ publication : "se publica"
```

`webhook_event` guarda los eventos ignorados o fallidos y no se relaciona con las demás.

## Normas

- Una migración ya compartida no se modifica: se crea la siguiente versión.
- El motor se conecta con `contractguard_app`, sin permisos para cambiar el esquema. El propietario solo se usa para migrar.
- Dos reglas dependen de varias tablas y las aplica el motor: declarar dependencias o compartir una conexión solo entre proyectos relacionados, y no eliminar una relación en uso.
