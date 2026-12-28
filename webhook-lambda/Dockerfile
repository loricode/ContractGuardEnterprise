# syntax=docker/dockerfile:1
FROM node:22-alpine AS sources
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .

FROM sources AS test
CMD ["npm", "test"]

FROM sources AS build
RUN npm run build
