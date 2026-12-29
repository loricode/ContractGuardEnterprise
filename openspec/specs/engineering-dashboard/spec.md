# engineering-dashboard Specification

## Purpose
Ofrece a los equipos de ingeniería una vista clara de sus APIs, las dependencias entre servicios y el riesgo de los cambios propuestos.
## Requirements
### Requirement: Resumen de compatibilidad
El dashboard MUST mostrar, para los últimos 30 días, el número de análisis por decisión, el porcentaje de análisis sin cambios `BREAKING`, su evolución semanal y los servicios con mayor riesgo.

#### Scenario: Periodo con análisis
- **WHEN** hay 10 análisis en el periodo y 3 contienen cambios `BREAKING`
- **THEN** la compatibilidad mostrada es del 70 %

#### Scenario: Periodo sin análisis
- **WHEN** no hay análisis en el periodo
- **THEN** se indica que no hay datos y no se muestra un porcentaje

### Requirement: Vista por proyecto
El dashboard MUST permitir ver los datos de un proyecto, de este junto con sus proyectos relacionados o de todos, y MUST mostrar las relaciones del proyecto y el nombre de su conexión de GitHub, sin secretos.

#### Scenario: Incluir proyectos relacionados
- **WHEN** el usuario elige `Ventas` e incluye los proyectos relacionados
- **THEN** el resumen, el catálogo, el grafo y el historial muestran también los datos de `Facturación`

### Requirement: Catálogo y grafo de servicios
El dashboard MUST permitir buscar servicios, distinguir su proyecto y estado operativo, consultar sus revisiones, propietarios y dependencias, y visualizar el grafo entre consumidores y proveedores. La información del grafo MUST estar disponible también como lista.

#### Scenario: Servicio seleccionado
- **WHEN** el usuario selecciona un servicio en el grafo
- **THEN** se destacan sus consumidores y proveedores directos y se muestra su detalle

### Requirement: Detalle del análisis
El dashboard MUST mostrar la decisión con sus motivos, los factores del riesgo, los cambios filtrables por severidad, los consumidores afectados con su camino y las pruebas recomendadas.

#### Scenario: Análisis bloqueado
- **WHEN** el usuario abre desde GitHub el enlace de un análisis bloqueado
- **THEN** ve qué cambios y consumidores causaron el bloqueo

### Requirement: Laboratorio de contratos
El dashboard MUST permitir comparar dos contratos escritos, pegados o cargados desde un archivo, sin guardarlos.

#### Scenario: Contrato inválido
- **WHEN** uno de los contratos no es válido
- **THEN** se muestran sus errores y se conserva el texto introducido

### Requirement: Estados y accesibilidad
El dashboard MUST distinguir los estados de carga, vacío y error, ser utilizable con teclado y MUST NOT comunicar la severidad únicamente mediante el color.

#### Scenario: Servicio no disponible
- **WHEN** falla una consulta de datos
- **THEN** se muestra un error comprensible con la opción de reintentar

