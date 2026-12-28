# syntax=docker/dockerfile:1
FROM node:22-alpine AS runtime
WORKDIR /app
COPY package.json ./
COPY src ./src
USER node
EXPOSE 8089
CMD ["node", "src/main.js"]

FROM runtime AS test
COPY test ./test
CMD ["npm", "test"]
