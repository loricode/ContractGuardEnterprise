# impact-analysis Specification

## Purpose
Determina qué consumidores registrados pueden verse afectados por los cambios de un contrato y qué pruebas conviene ejecutar antes de desplegarlo.
## Requirements
### Requirement: Consumidores directos
El sistema MUST relacionar cada cambio `BREAKING` o `WARNING` con los consumidores que declararon usar la operación. El impacto es `CONFIRMED` si el cambio afecta a toda la operación o a un campo declarado (él mismo, uno de sus ascendientes o uno de sus descendientes), y `POTENTIAL` si el consumidor no declaró campos.

#### Scenario: Campo utilizado
- **WHEN** se elimina `response.email` y `billing-service` declaró usarlo
- **THEN** `billing-service` aparece como impacto directo `CONFIRMED`

#### Scenario: Campo no utilizado
- **WHEN** se elimina `response.email` y un consumidor solo declaró `response.name` en esa operación
- **THEN** ese consumidor no aparece como afectado

#### Scenario: Consumidor sin detalle de campos
- **WHEN** se elimina un campo de una operación usada por un consumidor que no declaró campos
- **THEN** el consumidor aparece como impacto directo `POTENTIAL`

#### Scenario: Parámetro modificado
- **WHEN** cambia el tipo de un parámetro opcional de una operación usada por un consumidor
- **THEN** el consumidor aparece como `POTENTIAL`, porque el uso de parámetros no se declara

#### Scenario: Petición con campo obligatorio nuevo
- **WHEN** se añade un campo o parámetro obligatorio a la petición de una operación
- **THEN** todos los consumidores de la operación aparecen como `CONFIRMED`, aunque no declaren ese campo

### Requirement: Alcance del impacto
El sistema MUST incluir a los consumidores afectados de cualquier proyecto, indicar su proyecto y su estado operativo, y excluir los servicios `RETIRED`, que tampoco propagan impacto.

#### Scenario: Consumidor de un proyecto relacionado
- **WHEN** un cambio de `customer-api`, del proyecto `Ventas`, afecta a `billing-service`, del proyecto `Facturación`
- **THEN** `billing-service` aparece como afectado e identificado con su proyecto

#### Scenario: Consumidor retirado
- **WHEN** el único consumidor de una operación eliminada está `RETIRED`
- **THEN** no aparece ningún consumidor afectado

### Requirement: Impacto transitivo
El sistema MUST calcular por separado la propagación de los cambios `BREAKING` y la de los `WARNING`, e incluir como `TRANSITIVE` los servicios que dependen, directa o indirectamente, de un consumidor afectado, junto con el camino más corto. Cada servicio MUST aparecer una sola vez, prevaleciendo el impacto directo, y el proveedor modificado MUST NOT aparecer como afectado.

#### Scenario: Cadena de dependencias
- **WHEN** `web-portal` depende de `billing-service` y este resulta afectado por `customer-api`
- **THEN** `web-portal` aparece como `TRANSITIVE` con el camino `customer-api → billing-service → web-portal`

#### Scenario: Dependencia circular
- **WHEN** existe un ciclo entre servicios
- **THEN** el cálculo termina y no incluye servicios duplicados

### Requirement: Pruebas recomendadas
El sistema MUST recomendar una prueba de contrato por cada consumidor directo y operación afectada, e incluir la suite registrada cuando exista.

#### Scenario: Suite registrada
- **WHEN** la dependencia afectada declara la suite `billing-contract-tests`
- **THEN** la recomendación indica el consumidor, la operación y esa suite

### Requirement: Evaluación anticipada
El sistema MUST permitir evaluar un contrato propuesto frente al vigente de un servicio y devolver cambios, impacto, riesgo y decisión sin guardar nada.

#### Scenario: Contrato propuesto incompatible
- **WHEN** se evalúa un contrato que elimina un campo usado por un servicio en funcionamiento
- **THEN** la respuesta indica `BLOCKED` y el contrato vigente no cambia

### Requirement: Resultado histórico estable
El sistema MUST conservar los consumidores, su criticidad y su estado operativo utilizados en cada análisis guardado.

#### Scenario: Cambio posterior en el registro
- **WHEN** un consumidor modifica sus dependencias o su estado después de un análisis
- **THEN** el análisis anterior conserva su resultado original

