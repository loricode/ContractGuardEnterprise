# risk-assessment Specification

## Purpose
Convierte los cambios y su impacto en una puntuación de riesgo explicable y en una decisión clara para el Pull Request.
## Requirements
### Requirement: Puntuación de riesgo
El sistema MUST calcular una puntuación de 0 a 100 como suma de tres factores: severidad máxima (`BREAKING` 40, `WARNING` 20, resto 0); alcance (5 por consumidor directo y 2 por transitivo, con máximo de 30); y criticidad máxima entre los afectados (`LOW` 0, `MEDIUM` 10, `HIGH` 20, `CRITICAL` 30). El resultado MUST mostrar los puntos de cada factor.

#### Scenario: Cambio incompatible con impacto
- **WHEN** hay un cambio `BREAKING`, dos consumidores directos, uno transitivo y criticidad máxima `HIGH`
- **THEN** la puntuación es 72, con 40 por severidad, 12 por alcance y 20 por criticidad

#### Scenario: Sin cambios relevantes
- **WHEN** todos los cambios son `COMPATIBLE`
- **THEN** la puntuación es 0

### Requirement: Nivel de riesgo
El sistema MUST asignar `LOW` de 0 a 24, `MEDIUM` de 25 a 49, `HIGH` de 50 a 74 y `CRITICAL` de 75 a 100.

#### Scenario: Límite entre niveles
- **WHEN** la puntuación es 74 y después 75
- **THEN** el nivel es `HIGH` y después `CRITICAL`

### Requirement: Decisión del Quality Gate
El sistema MUST decidir `BLOCKED` si algún cambio `BREAKING` afecta, de forma directa o transitiva, al menos a un servicio `ACTIVE`; `WARNING` si no se cumple lo anterior pero existe algún cambio `BREAKING` o `WARNING`; y `PASSED` en los demás casos. La decisión MUST incluir sus motivos y MUST NOT depender de la puntuación.

#### Scenario: Servicio en funcionamiento afectado
- **WHEN** un cambio `BREAKING` afecta a un consumidor directo `ACTIVE`, `CONFIRMED` o `POTENTIAL`
- **THEN** la decisión es `BLOCKED` e identifica el cambio, el servicio y su proyecto

#### Scenario: Servicio en funcionamiento afectado indirectamente
- **WHEN** un cambio `BREAKING` afecta a un consumidor en `DEVELOPMENT` del que depende un servicio `ACTIVE`
- **THEN** la decisión es `BLOCKED` y muestra el camino hasta el servicio `ACTIVE`

#### Scenario: Solo servicios en desarrollo
- **WHEN** un cambio `BREAKING` afecta únicamente a servicios en `DEVELOPMENT`
- **THEN** la decisión es `WARNING` e identifica esos servicios

#### Scenario: Cambio incompatible sin consumidores conocidos
- **WHEN** hay un cambio `BREAKING` y ningún consumidor registrado usa lo modificado
- **THEN** la decisión es `WARNING` y advierte de que pueden existir consumidores sin registrar

#### Scenario: Cambios compatibles
- **WHEN** todos los cambios son `COMPATIBLE`
- **THEN** la decisión es `PASSED`

