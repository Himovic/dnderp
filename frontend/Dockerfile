# syntax=docker/dockerfile:1.7
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
# Optional corporate/proxy CA certificate (PEM) passed as build secret "extra_ca".
RUN --mount=type=cache,target=/root/.npm \
    --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then export NODE_EXTRA_CA_CERTS=/run/secrets/extra_ca; fi && \
    npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

FROM nginx:1.27-alpine
# Runtime configuration (API URL, OIDC issuer) is rendered at start-up from environment variables.
COPY deploy/nginx.conf /etc/nginx/conf.d/default.conf
COPY deploy/40-render-config.sh /docker-entrypoint.d/40-render-config.sh
COPY --from=build /src/dist/frontend/browser /usr/share/nginx/html
RUN chmod +x /docker-entrypoint.d/40-render-config.sh && \
    chown -R nginx:nginx /usr/share/nginx/html /var/cache/nginx /etc/nginx/conf.d && \
    touch /var/run/nginx.pid && chown nginx:nginx /var/run/nginx.pid
USER nginx
EXPOSE 8080
ENV API_URL=http://localhost:8080 \
    OIDC_ISSUER=http://localhost:8180/realms/dd-erp \
    OIDC_CLIENT_ID=dd-erp-web \
    OIDC_REQUIRE_HTTPS=false \
    ERP_ENVIRONMENT=DEV
