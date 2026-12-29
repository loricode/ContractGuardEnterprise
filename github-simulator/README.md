# Simulador de GitHub

Permite probar ContractGuard sin una cuenta de GitHub. Guarda todo en memoria: al reiniciarlo se pierde.

Reproduce los endpoints de la API REST que usa el motor: contenido de archivos, Pull Request, estados, comentarios y usuario. En `http://127.0.0.1:8089` muestra los Pull Requests con sus estados y comentarios, y permite fusionarlos, cerrarlos o repetir su webhook. También tiene un control propio en `/_sim`, que sustituye a la web de GitHub:

| Petición | Efecto |
|---|---|
| `POST /_sim/repositories` | Crea un repositorio: `{name, token, webhookUrl, webhookSecret, files}` |
| `POST /_sim/repositories/{dueño}/{repo}/pulls` | Abre un Pull Request: `{title, files}` |
| `POST …/pulls/{n}/commits` | Añade un commit: `{files}`; un archivo con valor `null` se elimina |
| `POST …/pulls/{n}/merge` | Fusiona, solo si `contractguard/quality-gate` está en `success` |
| `POST …/pulls/{n}/close` | Cierra sin fusionar |
| `POST …/pulls/{n}/redeliver` | Repite la última entrega, con el mismo identificador |
| `GET /_sim/repositories/{dueño}/{repo}` | Muestra archivos, Pull Requests, estados, comentarios y entregas |
| `PUT /_sim/outage` | `{"active": true}` hace que la API responda `503` |

`/_sim` no tiene autenticación: el puerto solo debe publicarse en el propio equipo.
