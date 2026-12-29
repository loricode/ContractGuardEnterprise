## Why

Hoy el resultado llega cuando el Pull Request ya está abierto. Quien cambia un contrato necesita saber antes, desde su terminal, si va a romper servicios en funcionamiento. También hace falta una forma de aplicar el control en integraciones continuas que no son GitHub.

## What Changes

- CLI `contractguard` en Go, un único ejecutable sin dependencias para Windows, Linux y macOS.
- `contractguard diff`: compara dos contratos.
- `contractguard check`: anticipa la decisión para un servicio registrado.
- Códigos de salida estables y salida JSON para automatizar.

Fuera de alcance: modificar el registro, publicar contratos y analizar sin conexión con la API.

## Capabilities

### New Capabilities

- `command-line`: comprobación de contratos desde la terminal.

### Modified Capabilities

Ninguna.

## Impact

- Nueva carpeta `cli` y suite `cli`, también en GitHub Actions.
- La API no cambia: se usan operaciones que ya existen y no guardan nada.
