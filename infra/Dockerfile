# syntax=docker/dockerfile:1
# El contexto "lambda" es la carpeta webhook-lambda; lo define compose.yaml.
FROM node:22-alpine AS build
WORKDIR /workspace
COPY --from=lambda package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY --from=lambda . .
RUN npm run build

FROM amazon/aws-cli:2.44.9
WORKDIR /infra
COPY template.yaml deploy.sh ./
COPY --from=build /workspace/dist ./dist
ENTRYPOINT ["sh", "deploy.sh"]
