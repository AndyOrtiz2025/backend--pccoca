#!/usr/bin/env bash
# Respaldo de PC Coca: base de datos + fotos y archivos + .env, cifrado, a Backblaze B2.
# Corre solo cada noche a las 3:15 (cron). También se puede correr a mano: ./respaldo.sh
# Guarda: uno por día de los últimos 30 días y uno por mes durante un año.
set -euo pipefail
cd "$(dirname "$0")"
set -a
# shellcheck disable=SC1091
. ./.env
set +a

echo "==> $(date '+%F %T') Respaldo"
mkdir -p respaldos/copia
docker compose exec -T postgres pg_dump -U pccoca -d pccoca -Fc > respaldos/copia/pccoca.dump.tmp
mv respaldos/copia/pccoca.dump.tmp respaldos/copia/pccoca.dump
cp .env respaldos/copia/env
chmod 600 respaldos/copia/env

restic() {
	docker run --rm -e RESTIC_REPOSITORY -e RESTIC_PASSWORD -e B2_ACCOUNT_ID -e B2_ACCOUNT_KEY \
		-v "$PWD/respaldos/copia:/respaldo/base:ro" -v pccoca_media:/respaldo/media:ro \
		-v pccoca_restic_cache:/root/.cache/restic --hostname pccoca \
		restic/restic "$@"
}

# La primera vez crea el repositorio cifrado en Backblaze.
if ! restic cat config > /dev/null 2>&1; then
	restic init
fi
restic backup /respaldo --tag diario
restic forget --keep-daily 30 --keep-monthly 12 --prune

if [ -n "${AVISO_RESPALDO_URL:-}" ]; then
	curl -fsS -m 10 --retry 3 "$AVISO_RESPALDO_URL" > /dev/null || true
fi
echo "==> $(date '+%F %T') Respaldo listo"
