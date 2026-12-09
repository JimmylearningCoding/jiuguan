#!/usr/bin/env bash
set -euo pipefail
# 每日 MySQL 备份；上传 COS/OSS 请使用云厂商 CLI（coscmd/ossutil）。
# 用法：BACKUP_DIR=/data/backup ./backup.sh
ROOT="$(cd "$(dirname "$0")" && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$ROOT/backup}"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$BACKUP_DIR"
docker compose -f "$ROOT/docker-compose.yml" exec -T mysql \
  mysqldump -uroot -p"${MYSQL_ROOT_PASSWORD}" --single-transaction --routines --triggers "${DB_NAME:-somtop}" \
  | gzip > "$BACKUP_DIR/somtop-$STAMP.sql.gz"
find "$BACKUP_DIR" -name 'somtop-*.sql.gz' -mtime +30 -delete
echo "backup: $BACKUP_DIR/somtop-$STAMP.sql.gz"
