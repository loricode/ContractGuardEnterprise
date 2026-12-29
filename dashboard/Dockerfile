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

FROM nginx:1.30.9-alpine AS runtime
COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=build /workspace/dist /usr/share/nginx/html
USER nginx
EXPOSE 8080

# La versión de la imagen debe coincidir con la de @playwright/test.
FROM mcr.microsoft.com/playwright:v1.66.1-noble AS e2e
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build
CMD ["npm", "run", "e2e"]
