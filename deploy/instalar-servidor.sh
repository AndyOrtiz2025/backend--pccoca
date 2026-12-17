#!/usr/bin/env bash
# Prepara un servidor nuevo con Ubuntu 24.04 (se corre UNA vez, con sudo o como root):
#   Docker, cortafuegos, bloqueo de intentos de entrada, actualizaciones de seguridad automáticas,
#   hora de Guatemala, el usuario "pccoca" y la carpeta /opt/pccoca.
# Uso: sudo bash instalar-servidor.sh
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
	echo "Corre este script como root: sudo bash instalar-servidor.sh" >&2
	exit 1
fi

echo "==> Actualizando el sistema"
export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get upgrade -y
apt-get install -y ca-certificates curl gnupg ufw fail2ban unattended-upgrades

echo "==> Memoria de reserva (swap de 2 GB) por si un día se llena la RAM"
if [ -z "$(swapon --show)" ]; then
	fallocate -l 2G /swapfile
	chmod 600 /swapfile
	mkswap /swapfile
	swapon /swapfile
	echo "/swapfile none swap sw 0 0" >> /etc/fstab
fi

echo "==> Hora de Guatemala (los respaldos corren a las 3:15 a. m.)"
timedatectl set-timezone America/Guatemala

echo "==> Instalando Docker (repositorio oficial de Docker)"
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
. /etc/os-release
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
	> /etc/apt/sources.list.d/docker.list
apt-get update -y
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
systemctl enable --now docker

echo "==> Cortafuegos: solo SSH y la web"
ufw default deny incoming
ufw default allow outgoing
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw allow 443/udp
ufw --force enable

echo "==> Bloqueo automático de quien intente adivinar la contraseña de SSH"
systemctl enable --now fail2ban

echo "==> Actualizaciones de seguridad automáticas"
dpkg-reconfigure -f noninteractive unattended-upgrades

echo "==> Usuario pccoca (para no trabajar como root)"
if ! id pccoca > /dev/null 2>&1; then
	adduser --disabled-password --gecos "PC Coca" pccoca
fi
usermod -aG sudo,docker pccoca
# La llave SSH puede estar en root (Contabo, Hostinger) o en el usuario con el que se entró (OVH: ubuntu).
LLAVES=""
for f in "/home/${SUDO_USER:-}/.ssh/authorized_keys" /root/.ssh/authorized_keys; do
	if [ -s "$f" ]; then LLAVES="$f"; break; fi
done
if [ -n "$LLAVES" ]; then
	install -d -m 700 -o pccoca -g pccoca /home/pccoca/.ssh
	install -m 600 -o pccoca -g pccoca "$LLAVES" /home/pccoca/.ssh/authorized_keys
fi
install -d -o pccoca -g pccoca /opt/pccoca

echo "==> Respaldo diario a las 3:15 a. m."
cat > /etc/cron.d/pccoca-respaldo <<'CRON'
15 3 * * * pccoca /opt/pccoca/respaldo.sh >> /opt/pccoca/respaldos/respaldo.log 2>&1
CRON
chmod 644 /etc/cron.d/pccoca-respaldo

echo "==> Entrada por SSH solo con llave"
if [ -s /home/pccoca/.ssh/authorized_keys ]; then
	cat > /etc/ssh/sshd_config.d/90-pccoca.conf <<'SSH'
PasswordAuthentication no
PermitRootLogin no
SSH
	# Ubuntu 24.04 enciende SSH al conectarse (ssh.socket): si no está corriendo, la regla aplica en la próxima entrada.
	systemctl try-reload-or-restart ssh.service || true
	echo "    Listo: desde ahora se entra con: ssh pccoca@IP-DEL-SERVIDOR"
else
	echo "    AVISO: no encontré tu llave SSH; la entrada con contraseña sigue activa."
	echo "    Sigue el paso de la guía para agregar tu llave y vuelve a correr este script."
	echo "    Mientras tanto, ponle contraseña al usuario: passwd pccoca"
fi

echo
echo "Servidor listo. Sigue con el paso 5 de GUIA-DESPLIEGUE.md."
