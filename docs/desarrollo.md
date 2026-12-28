# Desarrollo

Requisitos: Docker y Node.js 22 o posterior. Maven y Java 17 se ejecutan dentro de Docker.

| Comando | Qué hace |
|---|---|
| `node scripts/test.mjs` | Ejecuta todas las suites en paralelo |
| `node scripts/test.mjs engine lambda` | Ejecuta solo las suites indicadas |
| `node scripts/smoke-lambda.mjs` | Despliega la Lambda en un LocalStack temporal y comprueba Secrets Manager y SQS |

Las suites son `engine`, `database`, `lambda`, `dashboard` y `e2e`. El comando termina con error si falla cualquiera.

La comprobación de la Lambda da a LocalStack acceso al socket de Docker, que equivale a control sobre Docker en el equipo. Es solo para desarrollo.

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
