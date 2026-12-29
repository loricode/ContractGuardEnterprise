# Desarrollo

Requisitos: Docker y Node.js 22 o posterior. Maven y Java 17 se ejecutan dentro de Docker.

| Comando | Qué hace |
|---|---|
| `node scripts/test.mjs` | Ejecuta todas las suites en paralelo |
| `node scripts/test.mjs engine lambda` | Ejecuta solo las suites indicadas |
| `node scripts/smoke-github.mjs` | Recorre el sistema completo en un entorno temporal: webhook, análisis, bloqueo, caída de GitHub, fusión y dashboard |
| `node scripts/github-secret.mjs <id>` | Guarda el token y el secreto de webhook de una conexión en LocalStack |

Las suites son `engine`, `database`, `lambda`, `simulator`, `dashboard` y `e2e`. El comando termina con error si falla cualquiera.

LocalStack recibe acceso al socket de Docker para ejecutar la Lambda, lo que equivale a control sobre Docker en el equipo. Es solo para desarrollo.

La suite `engine` crea un PostgreSQL temporal con las migraciones de `database` y lo elimina al terminar.

## Motor y API

Con el archivo `.env` completo:

```sh
docker compose up -d --build --wait engine
```

- API: `http://127.0.0.1:8081/api/v1`
- Documentación interactiva: `http://127.0.0.1:8081/swagger-ui/index.html`

Las modificaciones exigen la cabecera `X-API-Key` con el valor de `CONTRACTGUARD_API_KEY`. Las lecturas, la comparación de contratos y la evaluación anticipada no la necesitan, porque no guardan nada; por eso el puerto solo se publica en este equipo.

Orden habitual para obtener una decisión:

1. Crear los proyectos y, si procede, relacionarlos.
2. Registrar los servicios y publicar el contrato del proveedor.
3. Declarar qué operaciones y campos usa cada consumidor.
4. Enviar el contrato propuesto a `POST /services/{id}/evaluations`.

## Dashboard

```sh
docker compose up -d --build --wait dashboard
```

Se abre en `http://127.0.0.1:8088`. Solo consulta datos: los proyectos, servicios y dependencias se registran con la API. No tiene inicio de sesión, así que no debe exponerse fuera del equipo.

Para modificarlo con recarga inmediata, con el motor en marcha: `npm ci` y `npm run dev` en `dashboard`. La suite `dashboard` prueba las páginas con una API simulada; `e2e` comprueba la aplicación compilada en un navegador: accesibilidad en modo claro y oscuro, móvil y teclado.

## Pull Requests con el simulador de GitHub

```sh
docker compose up -d --build --wait dashboard github-simulator
```

1. Crear una conexión con `POST /github-connections` y `{"name": "Demo", "apiUrl": "http://github-simulator:8089"}`. La respuesta incluye su `webhookUrl`.
2. Asignarla con `PUT /projects/{id}/github-connection/{conexión}`. Solo pueden compartirla proyectos relacionados entre sí.
3. Guardar su token y su secreto de webhook con `node scripts/github-secret.mjs <id>`. LocalStack los pierde al reiniciarse.
4. Registrar el servicio con `repository` y `contractPath`, y crear ese repositorio en el simulador con el mismo token, secreto y `webhookUrl`.
5. Abrir un Pull Request en el simulador. Sus órdenes están en [su documentación](../github-simulator/README.md).

## Usar GitHub real

- El token necesita, en cada repositorio, lectura de contenidos y escritura de Pull Requests y de estados de commit. Debe ser un token personal, clásico o detallado: ContractGuard identifica sus comentarios por el usuario del token.
- El webhook se configura con la `webhookUrl` de la conexión, tipo `application/json`, su secreto y solo el evento *Pull requests*. GitHub debe poder alcanzar esa dirección, así que no sirve la de LocalStack.
- Para que el bloqueo sea efectivo hay que exigir la comprobación `contractguard/quality-gate` en la protección de la rama principal. Sin esa regla, GitHub muestra el fallo pero permite fusionar.

## Diagnóstico

Un evento que falla se reintenta cinco veces, durante unos once minutos; después pasa a la cola de fallidos y el commit queda en `error`. Los eventos ignorados o fallidos se guardan en `webhook_event` con su motivo, y las publicaciones pendientes en `publication`. Para repetir un análisis fallido basta con reenviar la entrega desde GitHub.
