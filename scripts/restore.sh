#!/usr/bin/env bash
# Restaura un respaldo en una base VACÍA y muestra cuántos datos quedaron.
# Nunca pisa una base con tablas: crea primero una base nueva y apunta aquí.
#
# Uso: restore.sh archivo.dump
#
# Destino (una de las dos):
#   TARGET_URL=postgresql://usuario:clave@host:5432/base_destino
#   o las variables PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE (de la base destino)
# Opcional: PG_BIN  carpeta de psql/pg_restore si no están en el PATH
set -euo pipefail

archivo="${1:-}"
if [ -z "$archivo" ] || [ ! -f "$archivo" ]; then
  echo "Uso: restore.sh archivo.dump" >&2
  exit 2
fi
if [ -z "${TARGET_URL:-}" ] && [ -z "${PGDATABASE:-}" ]; then
  echo "Falta TARGET_URL o PGDATABASE (base destino)" >&2
  exit 2
fi

PG_BIN="${PG_BIN:-}"
[ -n "$PG_BIN" ] && PG_BIN="${PG_BIN%/}/"

psql_destino() {
  if [ -n "${TARGET_URL:-}" ]; then "${PG_BIN}psql" "$TARGET_URL" -v ON_ERROR_STOP=1 -tA "$@"
  else "${PG_BIN}psql" -v ON_ERROR_STOP=1 -tA "$@"; fi
}

existentes=$(psql_destino -c "select count(*) from information_schema.tables where table_schema='public'")
if [ "$existentes" != "0" ]; then
  echo "La base destino ya tiene $existentes tablas. Restaura en una base vacía." >&2
  exit 1
fi

if [ -n "${TARGET_URL:-}" ]; then
  "${PG_BIN}pg_restore" --no-owner --no-privileges --exit-on-error --dbname="$TARGET_URL" "$archivo"
else
  "${PG_BIN}pg_restore" --no-owner --no-privileges --exit-on-error --dbname="$PGDATABASE" "$archivo"
fi

echo "Restauración terminada. Filas por tabla:"
psql_destino -c "select relname || ': ' || n_live_tup from pg_stat_user_tables order by relname" || true
psql_destino -c "analyze"
psql_destino -c "select 'migraciones aplicadas: ' || count(*) || ' (última: ' || coalesce(max(version::int)::text, '-') || ')' from flyway_schema_history where success" || true
