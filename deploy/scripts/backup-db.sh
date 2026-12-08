#!/usr/bin/env bash
set -euo pipefail
umask 077

root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
env_file="${HRMS_ENV_FILE:-$root/.env.prod}"
backup_dir="${BACKUP_DIR:-$root/deploy/backups}"
compose=(docker compose --project-directory "$root" --env-file "$env_file"
    -f "$root/docker-compose.prod.yml" --profile db)
timestamp="$("${compose[@]}" exec -T postgres env TZ=Asia/Ho_Chi_Minh date '+%Y%m%dT%H%M%S%z')"
mkdir -p -- "$backup_dir"
file="$backup_dir/hrms-db-$timestamp.sql.gz"
temp="$(mktemp "$backup_dir/.hrms-db.XXXXXX")"
trap 'rm -f -- "$temp"' EXIT

"${compose[@]}" exec -T postgres \
    sh -ec 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec pg_dump -w -U "$POSTGRES_USER" -d "$POSTGRES_DB"' \
    | gzip -c > "$temp"

gzip -t "$temp"
mv -- "$temp" "$file"
find "$backup_dir" -maxdepth 1 -type f -name 'hrms-db-*.sql.gz' -mmin +20160 -delete
printf 'Backup saved to %s\n' "$file"
