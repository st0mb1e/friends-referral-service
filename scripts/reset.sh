#!/usr/bin/env bash
# Возвращает базу к состоянию U1–U5 с кодами DEMO0001…0005.
set -euo pipefail
cd "$(dirname "$0")/.."

missing_tables() {
  echo "Сначала запустите приложение: таблицы создают миграции" >&2
  exit 1
}

print_users() {
  "$@" -Atc "select id, login, referral_code from users order by id"
}

if [[ "${DB_URL:-}" == jdbc:postgresql://* ]]; then
  rest="${DB_URL#jdbc:postgresql://}"
  host_port="${rest%%/*}"
  database="${rest#*/}"
  host="${host_port%%:*}"
  if [[ "$host_port" == *:* ]]; then
    port="${host_port##*:}"
  else
    port=5432
  fi
  export PGPASSWORD="${DB_PASSWORD:-friends}"
  arguments=(-h "$host" -p "$port" -U "${DB_USER:-friends}" -d "$database")
  psql "${arguments[@]}" -Atc "select 1 from users limit 1" >/dev/null 2>&1 || missing_tables
  psql "${arguments[@]}" -q -v ON_ERROR_STOP=1 -f scripts/seed.sql
  print_users psql "${arguments[@]}"
else
  docker compose exec -T db psql -U "${DB_USER:-friends}" -d friends \
    -Atc "select 1 from users limit 1" >/dev/null 2>&1 || missing_tables
  docker compose exec -T db psql -U "${DB_USER:-friends}" -d friends \
    -q -v ON_ERROR_STOP=1 < scripts/seed.sql
  print_users docker compose exec -T db psql -U "${DB_USER:-friends}" -d friends
fi
