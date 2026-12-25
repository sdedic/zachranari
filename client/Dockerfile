FROM node:22-alpine AS build
WORKDIR /workspace/client
COPY client/package.json client/package-lock.json ./
RUN npm ci
COPY client/ ./
COPY server/src/main/openapi/firefighters-api.yaml /workspace/server/src/main/openapi/firefighters-api.yaml
RUN npm run build

FROM nginxinc/nginx-unprivileged:stable-alpine
COPY client/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/client/dist /usr/share/nginx/html
EXPOSE 8080
