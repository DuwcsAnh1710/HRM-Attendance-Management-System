# Build context: the monorepo root
FROM node:24-alpine AS build
WORKDIR /build
COPY hrms-web/package.json hrms-web/package-lock.json ./
RUN npm ci
COPY hrms-web/ ./
ARG VITE_API_BASE_URL=/api
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL} VITE_USE_MOCK=false
RUN npm run build

FROM nginx:alpine AS runtime
ENV TZ=Asia/Ho_Chi_Minh \
    PORT=80 \
    HRMS_API_UPSTREAM=http://hrms-api:8080 \
    NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1 \
    NGINX_ENVSUBST_FILTER="^(PORT|HRMS_API_UPSTREAM|NGINX_LOCAL_RESOLVERS)$"
RUN apk add --no-cache tzdata ca-certificates
COPY --from=build /build/dist/ /usr/share/nginx/html/
COPY deploy/nginx/default.conf /etc/nginx/templates/default.conf.template
EXPOSE 80
HEALTHCHECK --interval=20s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -T 4 -O /dev/null "http://127.0.0.1:${PORT:-80}/" || exit 1
