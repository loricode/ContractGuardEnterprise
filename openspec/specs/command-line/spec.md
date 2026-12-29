# command-line Specification

## Purpose
Permite comprobar un cambio de contrato desde la terminal o desde cualquier integración continua, antes de abrir un Pull Request.
## Requirements
### Requirement: Comparación de dos contratos
La CLI MUST comparar dos contratos, indicados como archivos o uno de ellos por la entrada estándar, y mostrar cada cambio con su severidad, operación, ubicación y explicación. MUST terminar con código 1 si hay algún cambio `BREAKING` y con 0 en otro caso.

#### Scenario: Cambio incompatible entre archivos
- **WHEN** se comparan dos contratos y el segundo elimina un campo de la respuesta
- **THEN** se muestra el cambio como incompatible y el código de salida es 1

#### Scenario: Contrato por la entrada estándar
- **WHEN** se indica `-` en lugar de uno de los archivos
- **THEN** ese contrato se lee de la entrada estándar

### Requirement: Decisión anticipada
La CLI MUST evaluar un contrato propuesto para un servicio registrado, identificado por su nombre, y mostrar la decisión, sus motivos, el riesgo, los servicios afectados y las pruebas recomendadas. MUST terminar con código 1 si la decisión es `BLOCKED` y con 0 si es `PASSED` o `WARNING`.

#### Scenario: Cambio bloqueado
- **WHEN** el contrato propuesto rompe un servicio en funcionamiento
- **THEN** se muestra ese servicio y el código de salida es 1

#### Scenario: Cambio con advertencia
- **WHEN** el contrato propuesto solo afecta a servicios en desarrollo
- **THEN** se muestra la advertencia y el código de salida es 0

#### Scenario: Servicio desconocido
- **WHEN** el nombre no corresponde a ningún servicio registrado
- **THEN** se explica el error y el código de salida es 2

### Requirement: Fallo seguro
La CLI MUST terminar con código 2 y un mensaje comprensible si no puede completar la comprobación. MUST NOT terminar con 0 en ese caso.

#### Scenario: API no disponible
- **WHEN** la API no responde o devuelve un error
- **THEN** se explica el problema y el código de salida es 2

#### Scenario: Contrato inválido
- **WHEN** la API rechaza un contrato
- **THEN** se muestran sus errores y el código de salida es 2

#### Scenario: Respuesta inesperada
- **WHEN** la respuesta no contiene una decisión conocida
- **THEN** el código de salida es 2

### Requirement: Uso en automatización
La CLI MUST ofrecer el resultado completo en JSON con los mismos códigos de salida. Los errores MUST escribirse solo en la salida de error.

#### Scenario: Salida JSON
- **WHEN** se usa `--json`
- **THEN** la salida estándar contiene únicamente un documento JSON válido

### Requirement: Salida segura
La CLI MUST neutralizar los caracteres de control de los datos recibidos antes de mostrarlos como texto.

#### Scenario: Contrato con secuencias de terminal
- **WHEN** un valor del contrato contiene una secuencia de escape
- **THEN** la secuencia no llega a la terminal

