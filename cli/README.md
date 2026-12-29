# CLI

`contractguard` comprueba un cambio de contrato antes de abrir el Pull Request. Es un cliente de la API: aplica las mismas reglas que el Pull Request y no guarda nada.

## Obtener el ejecutable

Con Docker, desde la raíz del repositorio:

```sh
docker build --target binaries --output cli/dist cli
```

Genera en `cli/dist` un ejecutable para cada sistema: Windows, Linux y macOS. En Linux y macOS puede hacer falta `chmod +x`. No están firmados, así que Windows y macOS pueden mostrar un aviso.

## Uso

```sh
# ¿Se bloquearía este cambio de customer-api?
contractguard check --service customer-api api/openapi.yaml

# ¿Qué cambia entre dos contratos?
contractguard diff base.yaml propuesto.yaml

# Comparar con la rama principal
git show main:api/openapi.yaml | contractguard diff - api/openapi.yaml
```

| Opción | Uso |
|---|---|
| `--url` | Dirección de la API; también `CONTRACTGUARD_URL`. Por defecto, `http://127.0.0.1:8081` |
| `--json` | Resultado completo en JSON |

| Código de salida | Significado |
|---|---|
| `0` | Se puede continuar, con o sin advertencias |
| `1` | Bloqueado (`check`) o hay cambios incompatibles (`diff`) |
| `2` | No se pudo comprobar: API no disponible, contrato inválido o uso incorrecto |

`diff` no conoce a los consumidores: termina con `1` ante cualquier cambio incompatible, aunque `check` solo lo bloquee si afecta a un servicio en funcionamiento.

En integración continua basta con ejecutar `check`: los códigos `1` y `2` detienen el proceso. La API no tiene inicio de sesión, así que debe estar en una red privada accesible para quien la ejecuta.

## Pruebas

`node scripts/test.mjs cli`
