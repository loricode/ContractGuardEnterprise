## Context

La API ya compara contratos y anticipa decisiones sin guardar nada ni exigir clave. El equipo de desarrollo no tiene Go: se compila y prueba en Docker.

## Goals / Non-Goals

**Goals:** una respuesta clara en la terminal, uso sencillo en integración continua y nunca dar por bueno lo que no se pudo analizar.

**Non-Goals:** repetir las reglas en Go, administrar el registro.

## Decisions

### La CLI es un cliente de la API

Las reglas de compatibilidad viven solo en el motor. Una segunda implementación en Go acabaría dando resultados distintos a los del Pull Request.

*Coste:* necesita alcanzar la API.

### Solo la biblioteca estándar

Dos órdenes no justifican un framework como Cobra. A cambio, el análisis de argumentos admite opciones antes y después de los archivos con unas líneas propias.

### Tres códigos de salida

`0` se puede continuar, `1` el cambio se bloquea y `2` no se pudo comprobar. Separar `1` y `2` permite distinguir un contrato peligroso de una API caída; ambos detienen la integración continua. Una decisión desconocida cuenta como `2`.

### Texto neutralizado

Los nombres y valores del contrato pueden venir de terceros. Los caracteres de control se sustituyen antes de escribirlos, para que no alteren la terminal.

## Risks / Trade-offs

- La API no tiene inicio de sesión → la CLI está pensada para usarse donde la API ya es accesible: el propio equipo o una red privada.
- Los ejecutables no están firmados → Windows y macOS pueden mostrar un aviso.
