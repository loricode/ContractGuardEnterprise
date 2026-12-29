# Arquitectura y decisiones

## Recorrido de un Pull Request

```mermaid
sequenceDiagram
  participant G as GitHub
  participant L as Lambda
  participant Q as SQS
  participant M as Motor
  participant B as PostgreSQL
  G->>L: Webhook firmado
  L->>L: Comprueba la firma de la conexión
  L->>Q: Referencias del cambio, sin contratos
  L-->>G: 202
  Q->>M: Evento
  M->>G: Estado pendiente
  M->>G: Lee el contrato base y el propuesto
  M->>M: Compara, calcula impacto y riesgo, decide
  M->>B: Guarda el análisis y lo que falta publicar
  M->>G: Estado final y comentario
```

Si el motor falla, SQS reintenta el evento cinco veces y después lo pasa a la cola de fallidos; el commit queda en `error`. Si lo que falla es la publicación, el análisis ya está guardado y solo se reintenta el envío.

## Módulos del motor

```mermaid
flowchart TD
  bootstrap[bootstrap<br>API REST y configuración] --> infrastructure
  bootstrap --> application
  infrastructure[infrastructure<br>JPA, OpenAPI, GitHub, AWS] --> application
  application[application<br>casos de uso y puertos] --> domain[domain<br>reglas, impacto y riesgo]
```

`domain` solo usa el JDK. ArchUnit hace fallar la compilación si alguna dependencia va en sentido contrario.

## Datos

```mermaid
erDiagram
  github_connection |o--o{ project : autentica
  project ||--o{ project_relation : "se relaciona"
  project ||--o{ service : agrupa
  service ||--o{ contract_revision : publica
  service ||--o{ dependency : "consume o provee"
  service ||--o{ analysis : recibe
  service ||--o| last_merge : "última fusión"
  analysis ||--o{ publication : "pendiente de enviar"
```

`webhook_event` guarda, sin relaciones, los eventos ignorados o fallidos para su diagnóstico.

## Decisiones

| Decisión | Motivo | Coste o alternativa |
|---|---|---|
| Bloquear solo si el cambio afecta a un servicio en funcionamiento | Un bloqueo sin perjudicados reales acaba ignorándose | Depende de que las dependencias y el estado estén declarados; por defecto un servicio está en funcionamiento |
| Motor de comparación propio | Hace falta la ubicación exacta de cada cambio para saber a quién afecta | Más código que usar `openapi-diff` |
| CLI como cliente de la API | Una segunda implementación de las reglas en Go acabaría dando resultados distintos | Necesita alcanzar la API |
| Monolito modular | Con este tamaño, varios servicios añadirían red y consistencia distribuida sin aportar valor | Escala como una sola unidad |
| Lambda mínima y lógica en Java | Responde a GitHub en milisegundos y concentra las reglas en un lugar | Una pieza más que desplegar |
| Cola FIFO agrupada por repositorio | Los eventos de un repositorio se procesan en orden y sus fallos no frenan a otros | Menor rendimiento máximo que una cola normal |
| Resultado y publicaciones en la misma transacción (*outbox*) | Nunca hay un análisis guardado sin su aviso a GitHub | Un envío puede repetirse, así que debe ser idempotente |
| Estado de commit y no Checks API | Funciona con un token; la otra exige crear una GitHub App | Menos detalle en la interfaz de GitHub |
| Conexión de GitHub por proyecto, compartible entre relacionados | Evita dar las credenciales de un equipo a otro ajeno | Más configuración inicial |
| Análisis guardado como fotografía en `JSONB` | Un cambio posterior en el registro no altera una decisión pasada | Consultar dentro del resultado es más costoso |
| Simulador de GitHub como servicio HTTP | Prueba el adaptador real, no una imitación en memoria | Puede diferir de GitHub en casos no previstos |

El razonamiento completo está en el [documento de diseño](../openspec/changes/archive/2026-12-28-build-contractguard-mvp/design.md).

## Seguridad

- La firma del webhook se comprueba sobre el cuerpo original y con el secreto de esa conexión, antes de interpretarlo.
- Tokens y secretos solo están en Secrets Manager. No aparecen en la base de datos, las respuestas ni los registros.
- Los contratos con referencias externas se rechazan sin acceder a ellas, para evitar peticiones a destinos elegidos por terceros (SSRF).
- Los datos de los contratos se neutralizan antes de escribirlos en un comentario: no pueden crear menciones, enlaces ni HTML.
- El motor usa un usuario de PostgreSQL que no puede cambiar el esquema ni modificar contratos publicados.
