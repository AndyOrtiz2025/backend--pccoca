#!/usr/bin/env bash
# Restaura PC Coca desde el respaldo de Backblaze: base de datos, fotos y archivos.
# OJO: reemplaza lo que hay ahora en este servidor.
# Uso: ./restaurar.sh            (el respaldo más reciente)
#      ./restaurar.sh 3f2a9c1d   (uno en específico; la lista sale con ./restaurar.sh lista)
#      ./restaurar.sh env        (servidor nuevo: trae el .env guardado en el último respaldo)
set -euo pipefail
cd "$(dirname "$0")"
set -a
# shellcheck disable=SC1091
. ./.env
set +a

restic() {
	docker run --rm -e RESTIC_REPOSITORY -e RESTIC_PASSWORD -e B2_ACCOUNT_ID -e B2_ACCOUNT_KEY \
		-v "$PWD/respaldos/restaurado:/restaurado" -v pccoca_restic_cache:/root/.cache/restic \
		restic/restic "$@"
}

if [ "${1:-}" = "lista" ]; then
	restic snapshots
	exit 0
fi
# Servidor nuevo: el .env tiene solo los datos de Backblaze y RESTIC_PASSWORD; se trae el completo.
if [ "${1:-}" = "env" ]; then
	rm -rf respaldos/restaurado
	mkdir -p respaldos/restaurado
	restic restore latest --target /restaurado --include /respaldo/base/env
	cp .env .env.antes
	install -m 600 respaldos/restaurado/respaldo/base/env .env
	rm -rf respaldos/restaurado
	echo "Listo: .env restaurado (el anterior quedó en .env.antes). Revisa que DOMINIO sea el correcto."
	exit 0
fi
CUAL="${1:-latest}"

echo "Esto reemplaza la base de datos, las fotos y los archivos de ESTE servidor por el respaldo \"$CUAL\"."
read -r -p "Escribe SI para continuar: " respuesta
[ "$respuesta" = "SI" ] || { echo "Cancelado."; exit 1; }

echo "==> Descargando el respaldo"
rm -rf respaldos/restaurado
mkdir -p respaldos/restaurado
restic restore "$CUAL" --target /restaurado
DESDE=respaldos/restaurado/respaldo

echo "==> Deteniendo el sistema"
docker compose stop caddy frontend backend
docker compose up -d postgres
until docker compose exec -T postgres pg_isready -U pccoca -d pccoca > /dev/null 2>&1; do sleep 2; done

echo "==> Restaurando la base de datos"
docker compose exec -T postgres psql -U pccoca -d postgres -v ON_ERROR_STOP=1 \
	-c "DROP DATABASE IF EXISTS pccoca WITH (FORCE);" -c "CREATE DATABASE pccoca OWNER pccoca;"
docker compose exec -T postgres pg_restore -U pccoca -d pccoca --no-owner --exit-on-error < "$DESDE/base/pccoca.dump"

echo "==> Restaurando fotos y archivos"
# Los archivos quedan a nombre del usuario con el que corre el backend dentro de su imagen.
dueno=$(docker run --rm --entrypoint stat "ghcr.io/andyortiz2025/pccoca-backend:${VERSION:-latest}" -c "%u:%g" /app/data/media)
docker run --rm -e DUENO="$dueno" -v pccoca_media:/media -v "$PWD/$DESDE/media:/desde:ro" alpine sh -c \
	'find /media -mindepth 1 -delete && cp -a /desde/. /media/ && chown -R "$DUENO" /media'

echo "==> Arrancando"
docker compose up -d
rm -rf respaldos/restaurado
echo
echo "Restauración lista."
