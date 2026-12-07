#!/usr/bin/env bash
# D&D ERP — encrypted logical backup of the ERP and Keycloak databases, reported to the ERP (EXT-0421..0423).
#
# Usage: deploy/backup/backup.sh            (cron: 15 1 * * *  — the RPO rule OPS_BACKUP_RPO expects one success per 26 h)
#
# Environment (no secret in this file):
#   PGHOST, PGPORT, PGUSER, PGPASSWORD   PostgreSQL connection (or ~/.pgpass)
#   BACKUP_DATABASES                     databases to dump (default: "dd_erp keycloak")
#   BACKUP_DIR                           target directory (default: /var/backups/dd-erp), ideally a mounted remote volume
#   BACKUP_PASSPHRASE_FILE               file holding the encryption passphrase (AES-256, openssl); mandatory
#   BACKUP_RETENTION_DAYS                local retention (default 35, same as parameter ops.backup.retention-days)
#   ERP_API_URL, ERP_API_KEY             ERP API and the key of an API client with the technical role BACKUP_AGENT;
#                                        when unset, the run is not reported (the ERP then raises OPS_BACKUP_RPO)
set -euo pipefail

: "${BACKUP_PASSPHRASE_FILE:?BACKUP_PASSPHRASE_FILE is required (an unencrypted backup is refused by OPS_BACKUP_ENCRYPTED)}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/dd-erp}"
BACKUP_DATABASES="${BACKUP_DATABASES:-dd_erp keycloak}"
RETENTION="${BACKUP_RETENTION_DAYS:-35}"
STAMP="$(date -u +%Y%m%d-%H%M%S)"
STARTED="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
mkdir -p "$BACKUP_DIR"
umask 077

report() { # status file size sha256 detail
  [ -n "${ERP_API_URL:-}" ] && [ -n "${ERP_API_KEY:-}" ] || { echo "not reported (ERP_API_URL/ERP_API_KEY unset)"; return 0; }
  local ended; ended="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  curl -fsS -X POST "$ERP_API_URL/api/v1/platform/operations/backups" \
    -H "X-Api-Key: $ERP_API_KEY" -H 'Content-Type: application/json' \
    --data-binary @- <<JSON
{"kind":"FULL","target":"$2","startedAt":"$STARTED","endedAt":"$ended","status":"$1","sizeBytes":$3,
 "sha256":"$4","encrypted":true,"detail":"$5"}
JSON
  echo
}

ARCHIVE="$BACKUP_DIR/dd-erp-$STAMP.tar.enc"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
if ! (
  for db in $BACKUP_DATABASES; do
    pg_dump --format=custom --no-owner --file "$WORK/$db.dump" "$db"
  done
  tar -C "$WORK" -cf - . | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt \
    -pass "file:$BACKUP_PASSPHRASE_FILE" -out "$ARCHIVE"
); then
  report FAILED "$ARCHIVE" 0 "" "pg_dump or encryption failed"
  exit 1
fi
SHA="$(sha256sum "$ARCHIVE" | cut -d' ' -f1)"
SIZE="$(stat -c %s "$ARCHIVE")"
echo "$SHA  $(basename "$ARCHIVE")" > "$ARCHIVE.sha256"
report SUCCESS "$ARCHIVE" "$SIZE" "$SHA" "databases: $BACKUP_DATABASES"
find "$BACKUP_DIR" -name 'dd-erp-*.tar.enc*' -mtime +"$RETENTION" -delete
echo "backup $ARCHIVE ($SIZE bytes, sha256 $SHA)"
