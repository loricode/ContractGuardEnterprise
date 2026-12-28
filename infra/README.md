# Infraestructura

`template.yaml` es la misma plantilla CloudFormation para LocalStack y AWS. Crea la Lambda con su URL pública, la cola de eventos, la de fallidos y los permisos mínimos de la Lambda y del motor.

En local la despliega el servicio `infra` de Compose. Para AWS, con las credenciales en el entorno y sin `AWS_ENDPOINT_URL`:

```sh
docker build -t contractguard-infra --build-context lambda=webhook-lambda infra
docker run --rm -e AWS_REGION -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_SESSION_TOKEN \
  -e ARTIFACT_BUCKET=<bucket propio> contractguard-infra
```

El despliegue en AWS no se ha probado: solo se ha comprobado en LocalStack, que no aplica los permisos IAM.

Los secretos no están en la plantilla. Cada conexión tiene el suyo, `contractguard/github/<id>`, con el formato `{"token": "…", "webhookSecret": "…"}`.
