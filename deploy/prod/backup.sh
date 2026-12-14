#!/usr/bin/env bash
# Production backup for SOMTOP single-node deployment.
# Run as root on the ECS (cron is installed by the deployment runbook).
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/opt/somtop/backups}"
DB_NAME="${DB_NAME:-somtop_prod}"
KEEP_DAYS="${KEEP_DAYS:-14}"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$BACKUP_DIR"

# Consistent InnoDB dump. The operator should configure binlog retention separately.
mysqldump --single-transaction --routines --triggers --databases "$DB_NAME" \
  | gzip -9 > "$BACKUP_DIR/db-$STAMP.sql.gz"

# Uploaded images are local in the current single-node release.
if [ -d /opt/somtop/uploads ]; then
  tar -C /opt/somtop -czf "$BACKUP_DIR/uploads-$STAMP.tar.gz" uploads
fi

# Keep Caddyfile and the systemd unit alongside the data snapshot.
tar -C / -czf "$BACKUP_DIR/config-$STAMP.tar.gz" \
  etc/caddy/Caddyfile etc/systemd/system/somtop.service etc/somtop/somtop.env 2>/dev/null || true

find "$BACKUP_DIR" -type f -mtime +"$KEEP_DAYS" -delete
echo "backup created: $STAMP (retention ${KEEP_DAYS} days)"
