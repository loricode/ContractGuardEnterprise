# github-integration Specification

## Purpose
Analiza automáticamente los Pull Requests de los repositorios registrados y publica el resultado donde el equipo toma la decisión de fusionar.
## Requirements
### Requirement: Conexión de GitHub por proyecto
El sistema MUST permitir configurar una conexión de GitHub por proyecto y usar la misma en varios proyectos relacionados. Cada conexión MUST tener su propia dirección de webhook, credenciales y secreto. Los valores secretos MUST NOT guardarse en la base de datos ni mostrarse en respuestas o registros.

#### Scenario: Conexión propia
- **WHEN** dos proyectos tienen conexiones distintas
- **THEN** los resultados de cada uno se publican únicamente con las credenciales de su conexión

#### Scenario: Conexión compartida
- **WHEN** `Ventas` y `Facturación` están relacionados y comparten una conexión
- **THEN** los Pull Requests de los repositorios de ambos se procesan con ella

#### Scenario: Compartir sin relación
- **WHEN** se asigna a un proyecto una conexión usada por otro proyecto no relacionado
- **THEN** el sistema rechaza la asignación

#### Scenario: Repositorio de otra conexión
- **WHEN** llega por una conexión un evento de un repositorio cuyo proyecto usa otra
- **THEN** el evento se registra como ignorado y no se publica nada

### Requirement: Recepción segura de webhooks
El sistema MUST verificar la firma HMAC SHA-256 sobre el cuerpo original, con el secreto de la conexión que recibe el webhook, antes de procesar un webhook. MUST aceptar las acciones `opened`, `reopened`, `synchronize` y `closed` de Pull Request e ignorar los demás eventos sin tratarlos como error.

#### Scenario: Firma válida
- **WHEN** llega un evento `synchronize` con firma válida
- **THEN** se encola para análisis y se responde `202` sin esperar el resultado

#### Scenario: Firma inválida
- **WHEN** la firma falta o no coincide
- **THEN** se responde `401` y no se encola nada

#### Scenario: Conexión desconocida
- **WHEN** la dirección del webhook no corresponde a ninguna conexión
- **THEN** se responde `401` y no se encola nada

#### Scenario: Fallo al encolar
- **WHEN** la cola no está disponible
- **THEN** se responde con un error `5xx` y no se confirma la recepción

### Requirement: Análisis del Pull Request
El sistema MUST comparar el contrato del commit base del Pull Request con el del commit propuesto, usando la ruta registrada del servicio. Un contrato eliminado MUST tratarse como la eliminación de todas sus operaciones.

#### Scenario: Contrato sin cambios
- **WHEN** el Pull Request no cambia el contrato
- **THEN** la decisión es `PASSED` e indica que no hay cambios de contrato

#### Scenario: Primer contrato
- **WHEN** el contrato no existe en la base y sí en el commit propuesto
- **THEN** la decisión es `PASSED` e indica que es un contrato nuevo

#### Scenario: Repositorio no registrado
- **WHEN** llega un evento de un repositorio sin servicio asociado
- **THEN** no se publica nada en GitHub y el evento queda registrado como ignorado

### Requirement: Estado del commit
El sistema MUST publicar el estado `contractguard/quality-gate` en el commit analizado: `pending` al comenzar, `success` para `PASSED` y `WARNING`, `failure` para `BLOCKED` o un contrato propuesto inválido, y `error` si el análisis no puede completarse.

#### Scenario: Cambio bloqueado
- **WHEN** la decisión es `BLOCKED`
- **THEN** el commit recibe el estado `failure` con un enlace al detalle del análisis

#### Scenario: Análisis no completado
- **WHEN** se agotan los reintentos del análisis
- **THEN** el commit recibe el estado `error`, nunca `success`

### Requirement: Comentario del Pull Request
El sistema MUST mantener un único comentario propio por Pull Request con decisión, riesgo, cambios, consumidores afectados con su proyecto y estado operativo, y pruebas recomendadas. El comentario MUST corresponder al commit más reciente.

#### Scenario: Nuevo commit
- **WHEN** se analiza un segundo commit del mismo Pull Request
- **THEN** se actualiza el comentario existente en lugar de crear otro

#### Scenario: Resultado atrasado
- **WHEN** termina el análisis de un commit que ya no es el más reciente
- **THEN** se publica el estado en ese commit pero no se modifica el comentario

### Requirement: Entregas repetidas y fallos temporales
El sistema MUST producir un solo análisis por servicio, Pull Request, commit base y commit propuesto, aunque el evento llegue varias veces. MUST reintentar los fallos temporales y conservar en una cola de fallidos los eventos que no pudieron procesarse.

#### Scenario: Evento duplicado
- **WHEN** GitHub entrega dos veces el mismo evento
- **THEN** existe un solo análisis y un solo comentario

#### Scenario: GitHub no disponible temporalmente
- **WHEN** GitHub falla y se recupera antes de agotar los reintentos
- **THEN** el análisis se completa y publica sin intervención

### Requirement: Publicación al fusionar
El sistema MUST registrar el contrato resultante como revisión vigente cuando se fusiona un Pull Request en la rama principal del repositorio.

#### Scenario: Pull Request fusionado
- **WHEN** llega un evento `closed` de un Pull Request fusionado en la rama principal
- **THEN** su contrato pasa a ser la revisión vigente con el commit de fusión

#### Scenario: Pull Request descartado
- **WHEN** se cierra un Pull Request sin fusionarlo
- **THEN** el registro no cambia

