# Backup job image: PostgreSQL 16 client tools, openssl and curl, running deploy/backup/backup.sh as a non-root user.
FROM postgres:16-alpine
RUN apk add --no-cache bash curl openssl coreutils && \
    addgroup -S -g 10001 backup && adduser -S -u 10001 backup -G backup
COPY backup.sh restore.sh /opt/dd-erp/
RUN chmod 0755 /opt/dd-erp/backup.sh /opt/dd-erp/restore.sh
USER 10001
ENTRYPOINT []
CMD ["/opt/dd-erp/backup.sh"]
