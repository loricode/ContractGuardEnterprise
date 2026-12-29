## 1. Base del proyecto

- [x] 1.1 Inicializar Git y crear la estructura `engine`, `webhook-lambda`, `dashboard`, `github-simulator`, `infra` y `docs`, con `.gitignore` y `.env.example`
- [x] 1.2 Crear los módulos Maven con Spring Boot en Java 17 y comprobar que compilan en Docker
- [x] 1.3 Comprobar que una Lambda Node.js mínima se ejecuta en LocalStack, lee un secreto y escribe en SQS
- [x] 1.4 Comprobar en Docker una prueba de React con Vitest y otra de navegador con Playwright, y fijar las versiones
- [x] 1.5 Crear las reglas de ArchUnit y verificar que una dependencia prohibida hace fallar la compilación
- [x] 1.6 Crear el script que ejecuta las suites en paralelo y devuelve error si falla cualquiera

## 2. Análisis de contratos

- [x] 2.1 Definir el modelo normalizado de contrato, operación, esquema y ubicación
- [x] 2.2 Implementar la lectura de OpenAPI 3.0 y 3.1 con límite de tamaño, errores claros y rechazo de referencias externas
- [x] 2.3 Implementar el recorrido comparativo con soporte de `allOf` y esquemas recursivos
- [x] 2.4 Implementar las reglas `BREAKING`, con una prueba por regla y dirección
- [x] 2.5 Implementar las reglas `WARNING` y `COMPATIBLE`, con sus pruebas
- [x] 2.6 Implementar la detección de posibles renombrados
- [x] 2.7 Verificar el ejemplo `customerId` → `id` y que el resultado sea determinista

## 3. Registro, impacto y riesgo

- [x] 3.1 Crear el proyecto `database` con las migraciones Flyway, el usuario de la aplicación y las pruebas del esquema contra PostgreSQL
- [x] 3.2 Implementar con sus repositorios JPA los proyectos, relaciones, servicios con estado operativo y revisiones de contratos, con sus casos de rechazo
- [x] 3.3 Implementar la declaración de dependencias y su validación contra el contrato vigente y la relación entre proyectos
- [x] 3.4 Implementar el impacto directo y transitivo, incluidos ciclos, ubicaciones recursivas equivalentes, camino más corto, otros proyectos y servicios retirados
- [x] 3.5 Implementar las pruebas recomendadas
- [x] 3.6 Implementar la puntuación, el nivel y la decisión, con pruebas de todos los límites y del bloqueo por servicios en funcionamiento
- [x] 3.7 Exponer la API REST con errores uniformes, clave de API para modificaciones y documentación OpenAPI
- [x] 3.8 Implementar la comparación sin persistencia y verificar que no guarda datos

## 4. Eventos y GitHub

- [x] 4.1 Implementar las conexiones de GitHub por proyecto o compartidas, con secretos en Secrets Manager
- [x] 4.2 Implementar la Lambda: firma por conexión, filtrado, normalización y envío a SQS, con pruebas de cada respuesta
- [x] 4.3 Crear la plantilla CloudFormation y desplegarla en LocalStack
- [x] 4.4 Crear el simulador de GitHub con los endpoints necesarios y el envío de webhooks firmados
- [x] 4.5 Implementar el adaptador de GitHub: contenidos, estado, comentario único y commit más reciente
- [x] 4.6 Implementar el consumidor de SQS y el análisis idempotente de Pull Requests
- [x] 4.7 Implementar la publicación con outbox y reintentos, probada con GitHub temporalmente caído
- [x] 4.8 Procesar la cola de fallidos y publicar el estado `error`
- [x] 4.9 Registrar el contrato vigente al fusionar en la rama principal

## 5. Dashboard

- [x] 5.1 Crear la base visual, la navegación, el selector de proyecto y relacionados, el cliente de la API y los estados de carga, vacío y error
- [x] 5.2 Implementar en el motor la consulta de métricas y mostrar el resumen de compatibilidad
- [x] 5.3 Implementar el catálogo y el detalle de cada servicio
- [x] 5.4 Implementar el grafo de dependencias y su lista equivalente
- [x] 5.5 Implementar el historial y el detalle de análisis
- [x] 5.6 Implementar el laboratorio de contratos
- [x] 5.7 Completar las pruebas con Vitest y Testing Library, y revisar el uso con teclado y lector de pantalla

## 6. Entrega y demostración

- [ ] 6.1 Completar Docker Compose con comprobaciones de salud, límites de memoria y puertos locales
- [ ] 6.2 Crear datos de demostración: dos proyectos relacionados y uno independiente, ocho servicios y tres Pull Requests con resultado aprobado, advertencia y bloqueado
- [ ] 6.3 Automatizar con Playwright la prueba extremo a extremo de los tres Pull Requests, un evento duplicado y una fusión
- [ ] 6.4 Crear el flujo de GitHub Actions con compilación y suites en paralelo
- [ ] 6.5 Escribir el README, los diagramas, las decisiones de arquitectura y la guía para conectar un proyecto real de GitHub
- [ ] 6.6 Verificar cada escenario de las specs y documentar qué prueba lo cubre
