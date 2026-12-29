# Conectar un proyecto real de GitHub

Esta guía usa GitHub y AWS reales, con el motor y el dashboard en tu equipo. **Este recorrido no se ha probado con cuentas reales**, solo con el simulador y LocalStack: empieza con un repositorio de prueba. AWS puede cobrar por la Lambda, SQS y Secrets Manager.

El motor no necesita recibir conexiones de Internet: lee los eventos de SQS. Solo la Lambda es pública.

## 1. Desplegar la recepción de webhooks

Con credenciales de AWS en el entorno que puedan crear Lambda, SQS, IAM, S3 y CloudFormation (en PowerShell, escribe la segunda orden en una sola línea):

```sh
docker build -t contractguard-infra --build-context lambda=webhook-lambda infra
docker run --rm -e AWS_REGION -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_SESSION_TOKEN \
  -e ARTIFACT_BUCKET=<nombre único de bucket> contractguard-infra
```

Al terminar muestra `WebhookBaseUrl` y `EnginePolicyArn`.

## 2. Arrancar el motor

Crea un usuario o rol de AWS que solo tenga la política `EnginePolicyArn`. Copia `.env.example` como `.env`, completa las contraseñas y añade:

```sh
AWS_REGION=<región del paso 1>
AWS_ACCESS_KEY_ID=<credencial del motor>
AWS_SECRET_ACCESS_KEY=<credencial del motor>
CONTRACTGUARD_WEBHOOK_URL=<WebhookBaseUrl>
```

```sh
docker compose -f compose.yaml -f compose.aws.yaml up -d --build --wait dashboard
```

## 3. Crear la conexión

En `http://127.0.0.1:8081/swagger-ui/index.html`, con la clave `CONTRACTGUARD_API_KEY`:

1. Crea el proyecto con `POST /projects`.
2. Crea la conexión con `POST /github-connections`, indicando solo el nombre. Guarda su `id` y su `webhookUrl`.
3. Asígnala con `PUT /projects/{proyecto}/github-connection/{conexión}`. Puedes repetirlo con otros proyectos relacionados con el primero.

## 4. Guardar el token y el secreto

En GitHub crea un token personal detallado, limitado a los repositorios que vas a conectar, con estos permisos:

| Permiso | Acceso |
|---|---|
| Contents | Lectura |
| Pull requests | Lectura y escritura |
| Commit statuses | Lectura y escritura |

Genera un secreto de webhook largo y aleatorio. En Secrets Manager, en la misma región, crea un secreto llamado `contractguard/github/<id de la conexión>` con este contenido:

```json
{"token": "<token de GitHub>", "webhookSecret": "<secreto del webhook>"}
```

El script `github-secret.mjs` solo sirve para LocalStack.

## 5. Registrar los servicios

Con la API:

1. `POST /services` para cada servicio. En los que publican una API indica `repository` (`propietario/nombre`) y `contractPath`, la ruta del contrato OpenAPI en el repositorio.
2. `POST /services/{id}/contracts` con el contrato actual de cada proveedor.
3. `PUT /services/{consumidor}/dependencies/{proveedor}` con las operaciones y los campos que usa cada consumidor. Cuanto más completo, más preciso es el bloqueo.

## 6. Configurar el repositorio

En **Settings → Webhooks → Add webhook**:

- **Payload URL:** la `webhookUrl` de la conexión.
- **Content type:** `application/json`.
- **Secret:** el secreto del webhook.
- **Eventos:** solo *Pull requests*.

Abre un Pull Request que cambie el contrato. Debe aparecer el estado `contractguard/quality-gate` y un comentario.

**Para que el bloqueo impida fusionar**, exige ese estado en la regla de protección de la rama principal: *Require status checks to pass* y selecciona `contractguard/quality-gate`. Sin la regla, GitHub muestra el fallo pero deja fusionar. El estado solo aparece en la lista después del primer análisis.

## Si algo no funciona

| Síntoma | Qué revisar |
|---|---|
| GitHub muestra `401` en la entrega | El secreto del webhook no coincide, o el secreto de AWS no tiene el nombre exacto |
| GitHub muestra `202` pero no aparece el estado | `docker compose logs engine`, y los motivos en la tabla `webhook_event`: el repositorio no está registrado o su proyecto usa otra conexión |
| El estado queda en `error` | La ruta del contrato no existe, faltan permisos en el token o el contrato de la rama principal no es válido |
| El enlace del comentario no abre | Apunta al dashboard de tu equipo; solo funciona ahí |

Si el contrato de la rama principal ya no es válido, el Pull Request que lo corrige también queda en `error`: un administrador debe fusionarlo.
