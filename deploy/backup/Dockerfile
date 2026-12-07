# syntax=docker/dockerfile:1.7
# Backup job image: PostgreSQL 16 client tools, openssl and curl, running deploy/backup/backup.sh as a non-root user.
FROM postgres:16-alpine
# Optional corporate/proxy CA certificate (PEM) passed as build secret "extra_ca"; used for apk only, not kept.
RUN --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then \
      cat /etc/ssl/certs/ca-certificates.crt /run/secrets/extra_ca > /tmp/ca.pem && \
      export SSL_CERT_FILE=/tmp/ca.pem SSL_CA_CERT_FILE=/tmp/ca.pem; \
    fi && \
    apk add --no-cache bash curl openssl coreutils && rm -f /tmp/ca.pem && \
    addgroup -S -g 10001 backup && adduser -S -u 10001 backup -G backup
COPY backup.sh restore.sh /opt/dd-erp/
RUN chmod 0755 /opt/dd-erp/backup.sh /opt/dd-erp/restore.sh
USER 10001
ENTRYPOINT []
CMD ["/opt/dd-erp/backup.sh"]
