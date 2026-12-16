#!/usr/bin/env bash
# Descarga la última versión publicada desde main y reinicia lo que cambió.
# También sirve para el primer arranque. Uso: ./actualizar.sh
set -euo pipefail
cd "$(dirname "$0")"

docker compose pull
docker compose up -d --remove-orphans
docker image prune -f > /dev/null

echo
docker compose ps
echo
echo "Listo. Si algo no arranca, revisa: docker compose logs --tail=100 backend"
