# Desarrollo

Requisitos: Docker y Node.js 22 o posterior. Maven y Java 17 se ejecutan dentro de Docker.

| Comando | Qué hace |
|---|---|
| `node scripts/test.mjs` | Ejecuta todas las suites en paralelo |
| `node scripts/test.mjs engine lambda` | Ejecuta solo las suites indicadas |
| `node scripts/smoke-lambda.mjs` | Despliega la Lambda en un LocalStack temporal y comprueba Secrets Manager y SQS |

Las suites son `engine`, `database`, `lambda`, `dashboard` y `e2e`. El comando termina con error si falla cualquiera.

La comprobación de la Lambda da a LocalStack acceso al socket de Docker, que equivale a control sobre Docker en el equipo. Es solo para desarrollo.
