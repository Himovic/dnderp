#!/usr/bin/env bash
# D&D ERP — restore of an encrypted backup produced by backup.sh (DRP exercise, EXT-0424..0426).
#
# Usage: deploy/backup/restore.sh <archive.tar.enc> [target-suffix]
#   Restores every dump of the archive into "<database><suffix>" (default suffix "_restore", so a DRP exercise never
#   overwrites production). Use an empty suffix "" only for a real disaster recovery, after stopping the backend.
# Environment: PGHOST, PGPORT, PGUSER, PGPASSWORD, BACKUP_PASSPHRASE_FILE (same as backup.sh).
# Afterwards: GET /api/v1/platform/audit/verify on the restored instance checks the hash chain of the audit log, and
# the exercise (incident time, restore time, checks) is recorded with POST /api/v1/platform/operations/dr-exercises,
# then validated by the security administrator (another user).
set -euo pipefail

ARCHIVE="${1:?usage: restore.sh <archive.tar.enc> [target-suffix]}"
SUFFIX="${2-_restore}"
: "${BACKUP_PASSPHRASE_FILE:?BACKUP_PASSPHRASE_FILE is required}"

if [ -f "$ARCHIVE.sha256" ]; then
  (cd "$(dirname "$ARCHIVE")" && sha256sum -c "$(basename "$ARCHIVE").sha256")
else
  echo "warning: no .sha256 file next to the archive, integrity not checked" >&2
fi
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass "file:$BACKUP_PASSPHRASE_FILE" -in "$ARCHIVE" \
  | tar -C "$WORK" -xf -
for dump in "$WORK"/*.dump; do
  db="$(basename "$dump" .dump)$SUFFIX"
  echo "restoring $(basename "$dump") into $db"
  createdb "$db" 2>/dev/null || true
  pg_restore --clean --if-exists --no-owner --dbname "$db" "$dump"
done
echo "restore finished at $(date -u +%Y-%m-%dT%H:%M:%SZ)"
