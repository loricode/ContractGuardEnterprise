## Context

La motivación está en `proposal.md`. El repositorio está vacío, así que no hay compatibilidad previa que mantener. Condiciones que influyen en el diseño:

- El equipo de desarrollo tiene Docker, Node y Java 21, pero no Maven, Go ni AWS CLI. Todo se compila y prueba en contenedores, con Java 17 para el motor.
- La demostración debe funcionar sin cuenta de AWS ni credenciales de GitHub.
- Se comprobó que LocalStack Community 4.14 inicia en este equipo sin token y responde a operaciones de SQS y Lambda. También ejecuta la Lambda desplegada con CloudFormation.

## Goals / Non-Goals

**Goals:**
- Un dominio Java sin dependencias de frameworks, donde añadir una regla no obligue a modificar las existentes.
- El mismo código para la demostración local y para GitHub y AWS reales; solo cambia la configuración.
- Resultados deterministas: con el mismo contrato y registro se obtiene la misma decisión.

**Non-Goals:**
- Alta disponibilidad o despliegue multirregión.
- Exponer la API o el dashboard en Internet sin añadir antes inicio de sesión.

## Decisions

### Flujo general

```mermaid
flowchart LR
  GH[GitHub o simulador] -->|webhook firmado| L[Lambda Node.js]
  L --> Q[SQS]
  Q --> E[Motor Java]
  Q -. reintentos agotados .-> D[Cola de fallidos]
  D --> E
  E -->|leer contratos, publicar resultado| GH
  E --> P[(PostgreSQL)]
  W[Dashboard React] -->|REST| E
```

La Lambda solo valida, normaliza y encola. El mensaje lleva referencias (conexión, repositorio, PR, acción, SHA base, SHA propuesto y SHA de fusión), nunca contratos. Así responde rápido a GitHub y toda la lógica de negocio queda en Java.
*Alternativa:* webhook directo a Java. Es más simple, pero acopla la recepción a la disponibilidad del motor.

### Proyectos y conexiones de GitHub

Un proyecto agrupa servicios y puede relacionarse con otros. La relación no es transitiva: A–B y B–C no relacionan A con C, para que nadie obtenga dependencias que no autorizó. El impacto, en cambio, sigue todas las dependencias declaradas, aunque crucen varios proyectos.

Cada conexión tiene una dirección de webhook propia, `/webhooks/{connectionId}`. PostgreSQL guarda su nombre, la URL base de GitHub y la referencia del secreto; el token y el secreto del webhook están en AWS Secrets Manager (LocalStack en local). La Lambda y el motor los leen con permisos mínimos y una caché breve, y los secretos se cargan por script, nunca desde el dashboard.
*Alternativa:* una configuración global de GitHub. Es más simple, pero obliga a compartir credenciales entre proyectos sin relación.

### Bloqueo según el estado operativo

Solo un servicio `ACTIVE` afectado por un cambio incompatible bloquea el PR. Es el estado predeterminado, de modo que olvidar indicarlo produce un bloqueo y no una aprobación por error. El estado se declara en el registro; no se detecta consultando los servicios desplegados.

### Motor como monolito modular con Clean Architecture

| Módulo Maven | Contenido | Puede depender de |
|---|---|---|
| `domain` | Modelo de contrato, reglas, impacto y riesgo | Solo el JDK |
| `application` | Casos de uso y puertos | `domain` |
| `infrastructure` | JPA, parser OpenAPI, GitHub y SQS | `application`, `domain` |
| `bootstrap` | API REST, configuración y arranque | Todos |

ArchUnit comprueba estas dependencias en cada compilación.
*Alternativa:* un microservicio por módulo funcional. Añadiría red y consistencia distribuida sin aportar valor con este tamaño.

### Motor de comparación propio

`swagger-parser` lee OpenAPI y un adaptador lo convierte en un modelo normalizado propio. Sobre ese modelo se ejecutan reglas `CompatibilityRule` (Strategy), cada una con un identificador estable. La lectura de los dos contratos se hace en paralelo con un `Executor` acotado.

- La resolución de referencias remotas se desactiva, y además se rechazan antes de invocar el parser. Esto evita peticiones a destinos elegidos por quien envía el contrato (SSRF).
- `allOf` se combina antes de comparar. `oneOf`, `anyOf` y `not` se comparan como un todo y generan `WARNING`.
- Los ciclos se cortan recordando los pares de esquemas activos. El cambio se informa una vez y se guarda qué ubicaciones son equivalentes (`response.children[]` y `response`), para que el análisis de impacto reconozca a quien use un campo anidado.
- Los esquemas idénticos en ambos contratos, incluido lo que referencian, se omiten. Además hay un límite de visitas, porque un contrato pequeño con referencias cruzadas puede generar un recorrido exponencial.
- No se comparan las cabeceras de respuesta, los enlaces, los *callbacks*, los webhooks ni los servidores.

*Alternativa:* `openapi-diff`. Ahorra trabajo, pero oculta la parte más valiosa del proyecto y no ofrece las ubicaciones que necesita el análisis de impacto.

### Patrones, solo donde resuelven algo

| Patrón | Uso |
|---|---|
| Strategy | Reglas de compatibilidad y factores de riesgo |
| Factory | Selección del lector según OpenAPI 3.0 o 3.1 |
| Repository | Puertos de persistencia implementados con JPA |
| Adapter | GitHub, SQS y parser OpenAPI |
| Observer | Evento `AnalysisCompleted`, que inicia la publicación en GitHub |

### Persistencia

Tablas principales: `project`, `project_relation`, `github_connection`, `service`, `contract_revision`, `dependency`, `analysis`, `publication` y `webhook_event`. Los contratos se guardan como texto original más un hash SHA-256 de su forma normalizada. El resultado completo del análisis se guarda en `JSONB` como fotografía histórica, con decisión, puntuación y fechas en columnas para las métricas. 

El proyecto `database` contiene todos los scripts y es la única fuente del esquema: Flyway los aplica desde un contenedor propio y el motor no ejecuta DDL. El motor se conecta con `contractguard_app`, un usuario sin permisos para cambiar el esquema ni modificar revisiones de contratos. Las restricciones que afectan a una sola tabla están en PostgreSQL; las que dependen de varias, como la relación entre proyectos, las aplica el motor en una transacción.
*Alternativa:* normalizar cada cambio y consumidor en tablas. No hay consultas que lo justifiquen todavía.

Las operaciones que comprueban y después escriben bloquean antes las filas implicadas: publicar bloquea el servicio, y declarar dependencias o eliminar una relación bloquean ambos proyectos en un orden fijo. La lectura de contratos grandes al publicar se hace fuera de la transacción.

El grafo se recorre en memoria con búsqueda en anchura. Con decenas o cientos de servicios no hace falta una base de datos de grafos.

### Idempotencia y publicación

- Una restricción única sobre servicio, PR, SHA base y SHA propuesto evita análisis duplicados con la entrega *al menos una vez* de SQS.
- La cola es FIFO y agrupa por conexión y repositorio: los eventos de un repositorio se procesan en orden y un fallo no detiene a los demás.
- Al fusionar se guarda la fecha de la última fusión de cada servicio. Una entrega repetida o atrasada no vuelve a poner en vigor un contrato superado.
- El análisis y una fila pendiente en `publication` se guardan en la misma transacción (*transactional outbox*). Tras confirmar, `AnalysisCompleted` dispara el envío, y un proceso periódico reintenta lo pendiente. Un fallo de GitHub no obliga a repetir el análisis.
- El comentario se localiza con una marca HTML invisible y el autor propio. Antes de escribirlo se comprueba que el SHA siga siendo el más reciente del PR.
- El motor también consume la cola de fallidos para publicar el estado `error` y guardar el evento para su diagnóstico.

### Estado de commit en lugar de Checks API

La Checks API exige crear una GitHub App. El estado de commit funciona con un token de permisos limitados y también puede ser obligatorio en la protección de la rama. El puerto `PullRequestGateway` permite cambiarlo más adelante.

### Simulador de GitHub

Un contenedor Node implementa solo los endpoints utilizados: contenido, estados, comentarios y Pull Request. El adaptador real no cambia; solo se configura otra URL base. Incluye una página que muestra el PR simulado y permite enviar los webhooks firmados.
*Alternativa:* una implementación falsa dentro de Java. Dejaría sin probar el adaptador HTTP real.

### Infraestructura

- Una plantilla CloudFormation define Lambda con Function URL, SQS, cola de fallidos y permisos mínimos; los secretos se cargan aparte. Se aplica igual en LocalStack y en AWS.
- Docker Compose levanta PostgreSQL, LocalStack, motor, dashboard (nginx) y simulador. Un contenedor de tarea única despliega la plantilla.
- Puertos, solo en `127.0.0.1`: dashboard 8088, API 8081, simulador 8089 y LocalStack 4566. PostgreSQL no se publica.
- Los secretos llegan por variables de entorno desde un `.env` excluido de Git, con un `.env.example` sin valores reales.

### Versiones

Spring Boot 4.2, swagger-parser 2.1, AWS SDK 2 para Java, React 19, Vite 8, Vitest 5, Playwright 1.66, Node 22 y PostgreSQL 17. Se fijan versiones exactas y se usan archivos de bloqueo.

### Pruebas

| Suite | Alcance |
|---|---|
| Dominio | Reglas, impacto y riesgo, con JUnit y sin Spring |
| Integración Java | Persistencia, API, SQS y adaptador de GitHub contra servicios reales en contenedores efímeros, con el usuario restringido de la aplicación |
| Lambda | Firma, filtrado y errores de cola, con Vitest |
| Dashboard | Componentes y lógica, con Vitest, Testing Library y API simulada con MSW |
| Extremo a extremo | Webhook firmado hasta el comentario, el estado y el dashboard, con Playwright |

Las cuatro primeras son independientes y se ejecutan en paralelo desde un único script.

Vitest se usa tanto en la Lambda como en el dashboard: comparte la configuración de Vite y evita mantener dos herramientas. Playwright cubre lo que exige un navegador real.
*Alternativa descartada:* Jasmine + Karma, porque Karma ya no recibe funcionalidades nuevas y su adaptador depende de una versión antigua de Jasmine.

## Risks / Trade-offs

- [El impacto depende de que los consumidores declaren sus dependencias] → Un cambio incompatible sin consumidores conocidos produce `WARNING`, nunca `PASSED`.
- [LocalStack usa el socket de Docker, lo que equivale a control sobre Docker en el equipo] → Imagen fijada, puerto solo local y uso exclusivo en desarrollo.
- [Las lecturas de la API no requieren inicio de sesión] → Publicación solo en `127.0.0.1`; añadir OIDC es requisito previo a cualquier exposición.
- [El estado operativo declarado puede quedar desactualizado] → El valor predeterminado es `ACTIVE` y cada análisis muestra el estado que utilizó.
- [Docker dispone de unos 8 GB de memoria] → Límites por contenedor y JVM ajustada; el entorno completo debe usar menos de 4 GB.
- [El simulador puede diferir de GitHub] → Se limita a los endpoints documentados y se incluye una guía para probar con un repositorio real.

## Migration Plan

No hay datos ni usuarios previos. Cada etapa deja el proyecto ejecutable y probado. En local, `docker compose down` detiene el entorno y conserva los datos. En AWS, la infraestructura se revierte eliminando el stack de CloudFormation; el motor y PostgreSQL quedan preparados como imágenes, sin elegir todavía un servicio de alojamiento.

## Open Questions

- Servicio de AWS para alojar el motor y PostgreSQL. No afecta a las specs ni a las tareas, porque el despliegue real no forma parte de este cambio.
