#!/usr/bin/env bash
# Crea el archivo .env con las claves largas ya generadas. Se corre UNA vez en /opt/pccoca.
# Uso: ./preparar.sh
set -euo pipefail
cd "$(dirname "$0")"

if [ -f .env ]; then
	echo "Ya existe .env: no lo toco (cambiar esas claves rompería la base de datos y los respaldos)." >&2
	exit 1
fi

clave() { openssl rand -base64 "$1" | tr -d '\n'; }
sin_simbolos() { openssl rand -hex "$1"; }

cp .env.example .env
chmod 600 .env
sed -i "s|^DB_PASSWORD=.*|DB_PASSWORD=$(sin_simbolos 24)|" .env
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(clave 48)|" .env
sed -i "s|^DATA_ENCRYPTION_KEY=.*|DATA_ENCRYPTION_KEY=$(clave 32)|" .env
sed -i "s|^RESTIC_PASSWORD=.*|RESTIC_PASSWORD=$(sin_simbolos 32)|" .env
mkdir -p respaldos

echo "Listo: .env creado con las claves generadas."
echo
echo "IMPORTANTE: copia estas dos líneas a un lugar seguro FUERA del servidor (gestor de contraseñas"
echo "o papel guardado). Sin ellas no se puede restaurar un respaldo:"
echo
grep -E '^(DATA_ENCRYPTION_KEY|RESTIC_PASSWORD)=' .env
echo
echo "Ahora abre .env (nano .env) y llena lo que falta: correos y contraseñas de Paola y Oscar,"
echo "la clave de Resend y los datos de Backblaze."
