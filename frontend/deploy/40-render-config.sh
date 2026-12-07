#!/bin/sh
# Writes /config.json for the Angular runtime configuration (never baked into the bundle) and the security headers
# of the web server, whose Content-Security-Policy allows only this origin, the API and the identity provider.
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

origin() {
  echo "$1" | sed -E 's#^(https?://[^/]+).*$#\1#'
}
API_ORIGIN=$(origin "${API_URL}")
IDP_ORIGIN=$(origin "${OIDC_ISSUER}")
CSP="default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; \
font-src 'self' data:; connect-src 'self' ${API_ORIGIN} ${IDP_ORIGIN}; frame-src 'none'; \
frame-ancestors 'none'; form-action 'self' ${IDP_ORIGIN}; base-uri 'self'; object-src 'none'; \
worker-src 'self'; manifest-src 'self'"
cat > /etc/nginx/conf.d/security-headers.inc <<CONF
add_header Content-Security-Policy "${CSP}" always;
add_header Strict-Transport-Security "max-age=${HSTS_MAX_AGE:-31536000}; includeSubDomains" always;
add_header X-Content-Type-Options "nosniff" always;
add_header X-Frame-Options "DENY" always;
add_header Referrer-Policy "no-referrer" always;
add_header Permissions-Policy "camera=(self), geolocation=(), microphone=()" always;
add_header Cross-Origin-Opener-Policy "same-origin" always;
add_header Cross-Origin-Resource-Policy "same-origin" always;
CONF
