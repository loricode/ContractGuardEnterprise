#!/bin/sh
# Despliega la plantilla. La misma orden sirve para LocalStack (AWS_ENDPOINT_URL) y para AWS.
set -eu
: "${ARTIFACT_BUCKET:?Falta el nombre del bucket para el código de la Lambda}"
export AWS_PAGER=""
if [ -n "${AWS_ENDPOINT_URL:-}" ]; then
    aws configure set default.s3.addressing_style path
fi
aws s3api head-bucket --bucket "$ARTIFACT_BUCKET" >/dev/null 2>&1 || aws s3 mb "s3://$ARTIFACT_BUCKET"
aws cloudformation package --template-file template.yaml --s3-bucket "$ARTIFACT_BUCKET" \
    --output-template-file /tmp/packaged.yaml >/dev/null
aws cloudformation deploy --template-file /tmp/packaged.yaml --stack-name contractguard \
    --capabilities CAPABILITY_IAM --no-fail-on-empty-changeset \
    --parameter-overrides "LocalUrlId=${LOCAL_URL_ID:-}"
aws cloudformation describe-stacks --stack-name contractguard \
    --query 'Stacks[0].Outputs[].[OutputKey,OutputValue]' --output text
