# contract-analysis Specification

## Purpose
Compara dos versiones de un contrato OpenAPI y explica qué cambió y si cada cambio puede romper a los clientes existentes.
## Requirements
### Requirement: Resultado de la comparación
El sistema MUST comparar un contrato base con uno propuesto e informar, por cada cambio, la regla aplicada, la operación, la ubicación, el valor anterior y el nuevo, una explicación y su severidad: `BREAKING`, `WARNING` o `COMPATIBLE`. La misma entrada MUST producir siempre el mismo resultado y orden.

#### Scenario: Contratos equivalentes
- **WHEN** los contratos solo difieren en formato, orden de claves o nombre de un parámetro de ruta
- **THEN** el resultado no contiene cambios

#### Scenario: Campo eliminado y tipo modificado
- **WHEN** la respuesta de `GET /customers/{id}` pasa de `customerId: string, name, email` a `id: integer, name`
- **THEN** informa como `BREAKING` la eliminación de `response.customerId` y `response.email`, y como `COMPATIBLE` la adición de `response.id`

### Requirement: Cambios incompatibles
El sistema MUST clasificar como `BREAKING`: una operación eliminada; un campo de respuesta eliminado; un campo de respuesta que deja de estar garantizado o pasa a admitir nulos; un tipo o formato incompatible; un parámetro o campo de petición nuevo y obligatorio, o que pasa a serlo; un valor de enumeración eliminado en la petición; un código de respuesta exitoso o un tipo de contenido eliminado; y un requisito de autenticación añadido.

#### Scenario: Parámetro obligatorio nuevo
- **WHEN** se añade un parámetro obligatorio a una operación existente
- **THEN** el cambio se informa como `BREAKING`

#### Scenario: Operación eliminada
- **WHEN** una operación del contrato base no existe en el propuesto
- **THEN** se informa un único cambio `BREAKING` para la operación, sin repetir cada uno de sus campos

### Requirement: Evaluación según la dirección
El sistema MUST evaluar los esquemas según se usen en la petición o en la respuesta.

#### Scenario: Ampliación de tipo
- **WHEN** un campo pasa de `integer` a `number`
- **THEN** es `COMPATIBLE` en la petición y `BREAKING` en la respuesta

#### Scenario: Valor de enumeración añadido
- **WHEN** se añade un valor a una enumeración
- **THEN** es `COMPATIBLE` en la petición y `WARNING` en la respuesta

### Requirement: Cambios que requieren revisión
El sistema MUST clasificar como `WARNING` un parámetro o campo opcional o requerido eliminado de la petición, una operación marcada como obsoleta, una respuesta de error modificada o eliminada, una restricción de valor modificada (longitud, rango, patrón, valor predeterminado y similares) y cualquier modificación de `oneOf`, `anyOf` o `not` que no pueda evaluar con certeza.

#### Scenario: Composición modificada
- **WHEN** cambian las alternativas de un `oneOf`
- **THEN** se informa un `WARNING` que solicita revisión manual y no se declara compatible

#### Scenario: Restricción modificada
- **WHEN** se añade una longitud máxima a un campo
- **THEN** se informa un `WARNING` con la restricción anterior y la nueva

### Requirement: Posible renombrado
El sistema MUST señalar un posible renombrado cuando, en el mismo objeto, el nombre de un campo eliminado y el de uno añadido coinciden o uno termina en el otro al ignorar mayúsculas y separadores. Esta indicación MUST NOT cambiar la severidad de los cambios.

#### Scenario: Identificador renombrado
- **WHEN** se elimina `customerId` de tipo `string` y se añade `id` de tipo `integer`
- **THEN** se indica un posible renombrado con cambio de tipo y la eliminación sigue siendo `BREAKING`

### Requirement: Esquemas recursivos
El sistema MUST completar el análisis de contratos con esquemas que se referencian a sí mismos.

#### Scenario: Categoría con subcategorías
- **WHEN** el esquema `Category` contiene una lista de `Category`
- **THEN** el análisis termina e informa los cambios del esquema sin repetirlos indefinidamente

### Requirement: Límite de complejidad
El sistema MUST detener el análisis de un contrato cuyo anidamiento supere los límites admitidos y MUST NOT presentarlo como compatible.

#### Scenario: Esquemas excesivamente enlazados
- **WHEN** un contrato válido supera el límite de complejidad
- **THEN** el análisis termina con un error que lo explica y sin decisión

### Requirement: Comparación sin persistencia
El sistema MUST ofrecer una comparación de dos contratos enviados por el usuario sin guardar los contratos ni el resultado.

#### Scenario: Comparación puntual
- **WHEN** se envían dos contratos válidos a la comparación puntual
- **THEN** se devuelven los cambios y el historial de análisis no se modifica

