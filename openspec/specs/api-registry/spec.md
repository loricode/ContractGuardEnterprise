# api-registry Specification

## Purpose
Mantiene el inventario de proyectos y servicios, sus contratos OpenAPI y las dependencias declaradas entre ellos, que son la base para calcular el impacto de un cambio.
## Requirements
### Requirement: Proyectos y proyectos relacionados
El sistema MUST agrupar los servicios en proyectos y permitir relacionar proyectos entre sí. Cada servicio MUST pertenecer a un solo proyecto. La relación MUST ser simétrica y MUST NOT extenderse a terceros proyectos.

#### Scenario: Proyecto con varios repositorios
- **WHEN** se registran en el proyecto `Ventas` tres servicios de repositorios distintos
- **THEN** los tres aparecen en ese proyecto

#### Scenario: Proyectos relacionados
- **WHEN** se relacionan `Ventas` y `Facturación`
- **THEN** los servicios de cada proyecto pueden declarar dependencias de los del otro

#### Scenario: Relación en uso
- **WHEN** se intenta eliminar una relación entre proyectos con dependencias declaradas
- **THEN** el sistema lo rechaza e indica qué dependencias la utilizan

### Requirement: Registro de servicios
El sistema MUST registrar cada servicio con proyecto, nombre único, equipo propietario, criticidad (`LOW`, `MEDIUM`, `HIGH` o `CRITICAL`), estado operativo (`DEVELOPMENT`, `ACTIVE` o `RETIRED`; `ACTIVE` si no se indica) y, opcionalmente, repositorio de GitHub y ruta del contrato. Un repositorio MUST estar asociado como máximo a un servicio.

#### Scenario: Registro correcto
- **WHEN** se registra `customer-api` con propietario y criticidad válidos
- **THEN** el servicio queda disponible en el catálogo con un identificador único

#### Scenario: Estado no indicado
- **WHEN** se registra un servicio sin estado operativo
- **THEN** queda como `ACTIVE`, es decir, en funcionamiento

#### Scenario: Nombre o repositorio duplicado
- **WHEN** se registra un servicio con un nombre o repositorio ya utilizado
- **THEN** el sistema rechaza la solicitud con un conflicto y no modifica el servicio existente

### Requirement: Revisiones inmutables de contratos
El sistema MUST guardar cada contrato publicado como una revisión inmutable y numerada, conservando la versión declarada en el contrato y, si existe, el commit de origen.

#### Scenario: Contrato modificado
- **WHEN** se publica un contrato con contenido distinto al de la revisión vigente
- **THEN** se crea la revisión siguiente, que pasa a ser la vigente, y las anteriores siguen consultables

#### Scenario: Contrato idéntico
- **WHEN** se publica un contrato con el mismo contenido que la revisión vigente
- **THEN** el sistema devuelve la revisión vigente sin crear otra

### Requirement: Validación de contratos
El sistema MUST aceptar contratos OpenAPI 3.0 y 3.1 en JSON o YAML de hasta 1 MB. MUST rechazar los inválidos indicando los errores y MUST rechazar referencias externas sin intentar descargarlas.

#### Scenario: Documento inválido
- **WHEN** se publica un documento que no es un contrato OpenAPI válido
- **THEN** el sistema lo rechaza con la lista de errores y no crea ninguna revisión

#### Scenario: Referencia externa
- **WHEN** un contrato contiene un `$ref` a una URL o a otro archivo
- **THEN** el sistema lo rechaza sin realizar ninguna petición a ese destino

### Requirement: Declaración de dependencias
El sistema MUST permitir que un consumidor declare las operaciones que usa de un proveedor de su mismo proyecto o de un proyecto relacionado y, opcionalmente, los campos y la suite de pruebas de cada operación. Los campos se expresan como `request.<ruta>` o `response.<ruta>`, con `[]` para los elementos de una lista.

#### Scenario: Dependencia con campos
- **WHEN** `billing-service` declara que usa `response.email` de `GET /customers/{id}`
- **THEN** la dependencia aparece en el grafo con esa operación y ese campo

#### Scenario: Proyecto no relacionado
- **WHEN** se declara una dependencia de un servicio de un proyecto no relacionado
- **THEN** el sistema la rechaza e indica que primero deben relacionarse los proyectos

#### Scenario: Operación inexistente
- **WHEN** se declara una operación que no existe en el contrato vigente del proveedor
- **THEN** el sistema rechaza la declaración e indica la operación desconocida

#### Scenario: Campo inexistente
- **WHEN** se declara un campo que la operación no tiene, por ejemplo `response.emial`
- **THEN** el sistema rechaza la declaración e indica el campo, y conserva la declaración anterior

### Requirement: Protección de modificaciones
El sistema MUST exigir una clave de API válida en toda operación que modifique el registro.

#### Scenario: Clave ausente o incorrecta
- **WHEN** se intenta modificar el registro sin una clave válida
- **THEN** el sistema responde con un error de autenticación y no aplica cambios

