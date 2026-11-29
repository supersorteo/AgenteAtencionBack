#!/usr/bin/env bash
# Respaldo de la base de datos en formato comprimido de PostgreSQL.
#
# Conexión (una de las dos):
#   DATABASE_URL=postgresql://usuario:clave@host:5432/base   (la que entrega Railway)
#   o las variables PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE
# Opcionales:
#   BACKUP_DIR  carpeta de destino (por defecto ./backups)
#   BACKUP_KEEP cuántos respaldos conservar (por defecto 14)
#   PG_BIN      carpeta de pg_dump/pg_restore si no están en el PATH
set -euo pipefail

PG_BIN="${PG_BIN:-}"
[ -n "$PG_BIN" ] && PG_BIN="${PG_BIN%/}/"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
BACKUP_KEEP="${BACKUP_KEEP:-14}"

if [ -z "${DATABASE_URL:-}" ] && [ -z "${PGDATABASE:-}" ]; then
  echo "Falta DATABASE_URL o PGDATABASE" >&2
  exit 2
fi

mkdir -p "$BACKUP_DIR"
destino="$BACKUP_DIR/respaldo-$(date -u +%Y%m%d-%H%M%S).dump"

if [ -n "${DATABASE_URL:-}" ]; then
  "${PG_BIN}pg_dump" --format=custom --no-owner --no-privileges --file="$destino" "$DATABASE_URL"
else
  "${PG_BIN}pg_dump" --format=custom --no-owner --no-privileges --file="$destino"
fi

# Un archivo que no se puede leer de vuelta no sirve como respaldo
tablas=$("${PG_BIN}pg_restore" --list "$destino" | grep -c " TABLE DATA " || true)
if [ "$tablas" -lt 1 ]; then
  echo "El respaldo $destino no contiene datos de tablas; se descarta" >&2
  rm -f "$destino"
  exit 1
fi

tam=$(du -h "$destino" | cut -f1)
echo "OK respaldo=$destino tamano=$tam tablas_con_datos=$tablas"

# Rotación: conserva solo los últimos BACKUP_KEEP
ls -1t "$BACKUP_DIR"/respaldo-*.dump 2>/dev/null | tail -n +"$((BACKUP_KEEP + 1))" | while read -r viejo; do
  rm -f "$viejo"
  echo "rotado $viejo"
done
