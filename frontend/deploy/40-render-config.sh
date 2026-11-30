#!/bin/sh
# Writes /config.json for the Angular runtime configuration (never baked into the bundle).
set -eu
cat > /usr/share/nginx/html/config.json <<JSON
{
  "apiUrl": "${API_URL}",
  "oidcIssuer": "${OIDC_ISSUER}",
  "oidcClientId": "${OIDC_CLIENT_ID}",
  "requireHttps": ${OIDC_REQUIRE_HTTPS},
  "environment": "${ERP_ENVIRONMENT}"
}
JSON
