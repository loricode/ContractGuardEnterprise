## Why

En una empresa con decenas de microservicios, un equipo puede modificar una API sin saber qué servicios dejarán de funcionar, y el problema aparece después del despliegue. ContractGuard traslada esa detección al Pull Request: compara contratos, identifica a los consumidores afectados y decide si el cambio puede avanzar.

## What Changes

- Proyectos que agrupan servicios y repositorios, con su propia conexión a GitHub o una compartida con proyectos relacionados.
- Registro de servicios con propietario, criticidad, estado operativo, contratos OpenAPI y dependencias declaradas entre consumidores y proveedores.
- Comparación de contratos que distingue petición y respuesta y clasifica cada cambio como incompatible, advertencia o compatible.
- Cálculo de los consumidores afectados, directos y transitivos, y de las pruebas de contrato que conviene ejecutar.
- Puntuación de riesgo explicable y decisión de Quality Gate: `PASSED`, `WARNING` o `BLOCKED`. Se bloquea cuando un cambio incompatible afecta a otro servicio que ya está en funcionamiento.
- Procesamiento de Pull Requests de GitHub: webhook firmado, análisis asíncrono, comentario y estado del commit.
- Dashboard con catálogo, grafo de dependencias, detalle de análisis, métricas y laboratorio para comparar dos contratos.
- Entorno local completo con Docker, incluido un simulador de GitHub para la demostración sin credenciales.

**Fuera de alcance en este cambio**

- CLI en Go; se analizará después.
- Localizar el archivo y la línea donde un consumidor usa un campo: exige analizar su código fuente.
- Inicio de sesión, roles y multiempresa.
- Excepciones manuales para aprobar un cambio bloqueado.
- Varios contratos por repositorio, y contratos GraphQL, gRPC o AsyncAPI.

## Capabilities

### New Capabilities
- `api-registry`: proyectos y sus relaciones, servicios, revisiones de contratos y dependencias declaradas.
- `contract-analysis`: detección y clasificación de cambios entre dos contratos OpenAPI.
- `impact-analysis`: consumidores afectados, propagación transitiva y pruebas recomendadas.
- `risk-assessment`: puntuación de riesgo y decisión del Quality Gate.
- `github-integration`: conexiones por proyecto, recepción de eventos y publicación de resultados en el Pull Request.
- `engineering-dashboard`: consulta visual de servicios, análisis, dependencias y métricas.

### Modified Capabilities

Ninguna; es el primer cambio del proyecto.

## Impact

- **Código nuevo**: motor Java, función Lambda, dashboard, simulador de GitHub e infraestructura.
- **APIs**: API REST propia documentada con OpenAPI y endpoint público de webhooks.
- **Dependencias externas**: GitHub REST API, AWS Lambda y SQS (LocalStack en local).
- **Equipo de desarrollo**: solo requiere Docker. LocalStack necesita acceso al socket de Docker para ejecutar la función Lambda.
- **Adopción**: para impedir realmente la fusión, el repositorio debe marcar el estado de ContractGuard como obligatorio en la protección de la rama.
