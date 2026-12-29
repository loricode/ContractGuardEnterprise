# ContractGuard Enterprise

[![CI](https://github.com/loricode/ContractGuardEnterprise/actions/workflows/ci.yml/badge.svg)](https://github.com/loricode/ContractGuardEnterprise/actions/workflows/ci.yml)

ContractGuard avisa, en el propio Pull Request, de que un cambio en una API va a romper otros servicios. Compara el contrato OpenAPI actual con el propuesto, busca qué servicios usan lo que cambia y **bloquea la fusión si alguno está en funcionamiento**.

![Comentario de ContractGuard en un Pull Request bloqueado](docs/imagenes/pull-request.png)

## Pruébalo

Solo necesitas Docker y Node.js 22 o posterior. No hacen falta cuentas de GitHub ni de AWS.

```sh
node scripts/demo.mjs
```

La primera vez descarga varias imágenes. Al terminar muestra las direcciones de:

- **Pull Requests:** un simulador de GitHub con tres cambios ya analizados: uno aprobado, uno con advertencia y uno bloqueado. Prueba a fusionar el bloqueado.
- **Dashboard:** compatibilidad, servicios, grafo de dependencias e historial de análisis.
- **API:** documentación interactiva.

Para eliminarlo todo: `node scripts/demo.mjs stop`.

### Desde la terminal

La [CLI](cli/README.md) anticipa la decisión antes de abrir el Pull Request, y sirve para cualquier integración continua. Con la demostración en marcha:

```sh
docker build --target binaries --output cli/dist cli
cli/dist/contractguard-windows-amd64.exe check --service customer-api demo/customer-api.bloqueado.yaml
```

## Cómo decide

| Situación | Decisión |
|---|---|
| Todos los cambios son compatibles | Aprobado |
| Hay un cambio incompatible, pero solo afecta a servicios en desarrollo o a ninguno registrado | Aprobado con advertencia |
| Un cambio incompatible afecta, de forma directa o indirecta, a un servicio en funcionamiento | **Bloqueado** |

Distingue la petición de la respuesta: ampliar un campo de `integer` a `number` es seguro en lo que la API recibe, pero no en lo que devuelve. También calcula un riesgo de 0 a 100 explicado por factores, que orienta la revisión pero no decide el bloqueo.

![Detalle de un análisis bloqueado en el dashboard](docs/imagenes/analisis.png)

![Grafo de dependencias con customer-api seleccionado](docs/imagenes/grafo.png)

## Cómo funciona

```mermaid
flowchart LR
  GH[GitHub] -->|webhook firmado| L[Lambda<br>Node.js + TypeScript]
  L --> Q[(SQS FIFO)]
  Q --> E[Motor<br>Java 17 + Spring Boot]
  Q -. reintentos agotados .-> D[(Cola de fallidos)] --> E
  E <--> P[(PostgreSQL)]
  E -->|estado y comentario| GH
  UI[Dashboard<br>React] --> E
  CLI[CLI<br>Go] --> E
```

| Carpeta | Contenido |
|---|---|
| [engine](engine) | Motor de análisis y API REST, con Clean Architecture comprobada en cada compilación |
| [webhook-lambda](webhook-lambda) | Recepción y verificación de webhooks |
| [dashboard](dashboard) | Interfaz web |
| [cli](cli) | Comprobación de contratos desde la terminal, en Go |
| [database](database) | Migraciones, permisos y pruebas del esquema |
| [infra](infra) | Plantilla CloudFormation, común a LocalStack y AWS |
| [github-simulator](github-simulator) | Sustituto local de GitHub |
| [openspec](openspec) | Requisitos y escenarios de cada capacidad |

## Documentación

- [Arquitectura y decisiones](docs/arquitectura.md)
- [Conectar un proyecto real de GitHub](docs/conectar-github.md)
- [Desarrollo y pruebas](docs/desarrollo.md)
- [Qué prueba cubre cada requisito](docs/cobertura.md)

## Límites

- El impacto depende de que cada servicio declare qué usa de los demás. Un cambio incompatible sin consumidores conocidos produce una advertencia, nunca un aprobado.
- No tiene inicio de sesión: la API y el dashboard solo se publican en el propio equipo.
- Está probado con el simulador y LocalStack, no contra cuentas reales de GitHub o AWS.
- No compara cabeceras de respuesta, enlaces, *callbacks*, webhooks ni servidores del contrato.
