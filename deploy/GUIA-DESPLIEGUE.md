# Guía para poner PC Coca en línea

Esta guía deja PC Coca funcionando en `https://pccoca.com`, con respaldos diarios y aviso si el sitio se cae. Se hace **una sola vez** y toma alrededor de una hora. Al final hay instrucciones para el día a día: publicar cambios, restaurar un respaldo y mudarse de servidor.

## Cómo queda armado

Un solo servidor (OVHcloud VPS-1: 2 núcleos, 4 GB de RAM, Ubuntu 24.04) con 4 programas en Docker:

| Programa | Qué hace | ¿Se ve desde internet? |
|---|---|---|
| **Caddy** | Puerta de entrada. Pone el candado HTTPS y lo renueva solo. | Sí (puertos 80 y 443) |
| **Frontend** | Las pantallas que usan Paola, Oscar y los empleados. | Solo a través de Caddy |
| **Backend** | Las reglas del negocio. | No |
| **PostgreSQL** | La base de datos: ventas, trámites, caja, clientes… | No |

Las fotos y archivos se guardan en el disco del servidor. Cada noche a las 3:15 a. m. se copia la base de datos, las fotos y las claves, **cifrado**, a Backblaze B2.

## Lo que se paga

| Qué | Dónde | Costo aproximado |
|---|---|---|
| Servidor VPS-1, sin compromiso | OVHcloud (US East, Virginia) | ~$5.35 al mes |
| Dominio `pccoca.com` | Cloudflare | ~$10.46 al año |
| Correos del sistema y de Paola | Resend + Cloudflare Email Routing | Gratis |
| Respaldos | Backblaze B2 | Gratis hasta 10 GB |
| Aviso si se cae | UptimeRobot (y opcional healthchecks.io) | Gratis |

---

## Paso 1. Publicar la primera versión

El servidor descarga el sistema ya armado desde GitHub. Para que exista esa versión:

1. En **cada repo** (`backend--pccoca` y `frontend_pccoca`), abre un Pull Request de `development` hacia `main` y fusiónalo con «Merge pull request».
2. En la pestaña **Actions** de cada repo, espera a que «Imagen Docker» termine en verde sobre `main`.
3. Revisa que en tu perfil de GitHub, pestaña **Packages**, aparezcan `pccoca-backend` y `pccoca-frontend`.

## Paso 2. Crear una llave SSH en tu computadora

La llave es como una llave física para entrar al servidor: mucho más segura que una contraseña. En **PowerShell**:

```powershell
ssh-keygen -t ed25519 -C "andy-pccoca"
```

Presiona Enter en todo (o ponle una frase si quieres). Luego muestra la parte pública, que es la que se comparte:

```powershell
Get-Content $env:USERPROFILE\.ssh\id_ed25519.pub
```

Copia esa línea completa (empieza con `ssh-ed25519`). **Nunca compartas** el archivo `id_ed25519` sin `.pub`.

## Paso 3. Comprar el dominio en Cloudflare

1. Crea una cuenta en [cloudflare.com](https://www.cloudflare.com).
2. Ve a **Domain Registration → Register Domains**, busca `pccoca.com` y cómpralo (1 año).

## Paso 4. Comprar el servidor en OVHcloud

1. En [us.ovhcloud.com/vps](https://us.ovhcloud.com/vps/) elige **VPS-1** → **Configure**.
2. **Commitment:** No commitment (mes a mes). **Location:** North America (US - East - Vint Hill). **Image:** Ubuntu **24.04**.
3. **Options:** ninguna (el respaldo automático estándar de OVH viene incluido; además usamos Backblaze).
4. Crea la cuenta (tipo **Particular**), paga y espera la validación.
5. Llega un correo de «tu VPS está listo» con la **IP** (algo como `51.81.12.34`) y el usuario **`ubuntu`**. La IP también sale en el Manager → **Bare Metal Cloud → Virtual private servers**.

> Si algún día se usa otro proveedor (Contabo, Hostinger…), la guía es la misma: solo cambia que ahí se entra como `root` en vez de `ubuntu`.

## Paso 5. Apuntar el dominio al servidor

En Cloudflare → `pccoca.com` → **DNS → Records**, agrega:

| Tipo | Nombre | Contenido | Proxy |
|---|---|---|---|
| A | `@` | la IP del servidor | **DNS only** (nube gris) |
| CNAME | `www` | `pccoca.com` | **DNS only** (nube gris) |

La nube debe quedar **gris**: así Caddy puede sacar el certificado HTTPS por su cuenta.

## Paso 6. Preparar el servidor

Desde PowerShell, dentro de la carpeta del repo `backend--pccoca` (con `development` actualizado):

```powershell
scp -r deploy ubuntu@IP-DEL-SERVIDOR:~/
ssh ubuntu@IP-DEL-SERVIDOR
```

(La primera vez pregunta si confías en el servidor: escribe `yes`. Si no pegaste la llave al comprar, te pedirá la contraseña del usuario `ubuntu` que te dio OVH.)

Si **no** pegaste la llave al comprar, agrégala ahora (pega tu línea `ssh-ed25519 ...` entre las comillas):

```bash
mkdir -p ~/.ssh && echo "ssh-ed25519 AAAA... andy-pccoca" >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys
```

Luego, en el servidor:

```bash
sudo bash ~/deploy/instalar-servidor.sh
sudo cp -r ~/deploy/. /opt/pccoca/ && sudo chmod +x /opt/pccoca/*.sh && sudo chown -R pccoca:pccoca /opt/pccoca
exit
```

El script instala Docker, el cortafuegos, el bloqueo de intentos de entrada, las actualizaciones de seguridad automáticas, la hora de Guatemala, 2 GB de memoria de reserva (swap), el respaldo de las 3:15 a. m. y el usuario `pccoca`. Desde ahora se entra así:

```powershell
ssh pccoca@IP-DEL-SERVIDOR
```

## Paso 7. Permiso para descargar el sistema desde GitHub

1. En GitHub: tu foto → **Settings → Developer settings → Personal access tokens → Tokens (classic) → Generate new token (classic)**.
2. Nombre: `servidor pccoca`. Vencimiento: **No expiration** (o 1 año y lo renuevas). Marca solo **`read:packages`**.
3. Copia el token y, en el servidor:

```bash
docker login ghcr.io -u AndyOrtiz2025
```

Pega el token cuando pida la contraseña (no se ve mientras lo pegas; es normal).

## Paso 8. Correo del sistema (Resend)

1. Crea una cuenta en [resend.com](https://resend.com).
2. **Domains → Add Domain** → `pccoca.com`. Resend te da unos registros DNS: agrégalos en Cloudflare → DNS (si Resend ofrece configurarlo automático con Cloudflare, acéptalo). Espera a que diga **Verified**.
3. **API Keys → Create API Key**, permiso **Sending access**, dominio `pccoca.com`. Copia la clave (empieza con `re_`).

## Paso 9. Respaldos (Backblaze B2)

1. Crea una cuenta en [backblaze.com](https://www.backblaze.com) y entra a **B2 Cloud Storage**.
2. **Buckets → Create a Bucket**: nombre único, por ejemplo `pccoca-respaldos-2026` (si está ocupado, agrégale algo). **Private**. Sin cifrado de Backblaze (ya va cifrado por nosotros).
3. **Application Keys → Add a New Application Key**: nombre `servidor pccoca`, acceso **solo a ese bucket**, **Read and Write**. Copia el **keyID** y la **applicationKey** (esta última solo se muestra una vez).

## Paso 10. Las claves del servidor

En el servidor:

```bash
cd /opt/pccoca
./preparar.sh
```

Te muestra dos líneas, `DATA_ENCRYPTION_KEY` y `RESTIC_PASSWORD`. **Cópialas a un lugar seguro fuera del servidor** (un gestor de contraseñas o un papel guardado), junto con el keyID y la applicationKey de Backblaze. Si el servidor se pierde, eso es lo único que hace falta para recuperar todo.

Ahora llena lo que falta:

```bash
nano .env
```

| Línea | Qué poner |
|---|---|
| `PAOLA_CORREO` | El correo de Paola (para recuperar su contraseña) |
| `PAOLA_CONTRASENA_INICIAL` | Una contraseña temporal: mínimo 8, con letras y números |
| `OSCAR_CORREO` / `OSCAR_CONTRASENA_INICIAL` | Lo mismo para Oscar |
| `RESEND_API_KEY` | La clave `re_...` del paso 8 |
| `RESTIC_REPOSITORY` | `b2:NOMBRE-DEL-BUCKET:pccoca` (ej. `b2:pccoca-respaldos-2026:pccoca`) |
| `B2_ACCOUNT_ID` | El keyID del paso 9 |
| `B2_ACCOUNT_KEY` | La applicationKey del paso 9 |

Guarda con `Ctrl+O`, Enter, y sal con `Ctrl+X`.

## Paso 11. ¡Arrancar!

```bash
./actualizar.sh
```

La primera vez tarda unos minutos (descarga todo y crea la base de datos). Luego abre **https://pccoca.com**:

1. Entra como **Paola** (usuario `paola`) y como **Oscar** (usuario `oscar`) con las contraseñas temporales, y **cámbienlas** en **Mi perfil**.
2. Oscar crea a los empleados en **Usuarios**.
3. Revisa «Olvidé mi contraseña» de Paola: debe llegarle el correo.

Las contraseñas temporales del `.env` ya no se usan (solo sirven la primera vez); puedes borrarlas de `.env` si quieres.

## Paso 12. Primer respaldo y prueba de restaurar (antes de usarlo de verdad)

```bash
./respaldo.sh
```

Debe terminar con «Respaldo listo». Ahora prueba que se puede volver atrás:

1. En PC Coca, crea un producto de prueba, por ejemplo «PRUEBA RESPALDO».
2. Corre `./respaldo.sh` otra vez.
3. Borra (desactiva) el producto en PC Coca.
4. Corre `./restaurar.sh` y escribe `SI`.
5. Entra de nuevo: el producto debe estar como antes de borrarlo. Ya puedes quitarlo.

## Paso 13. Avisos si algo falla

**Si el sitio se cae (UptimeRobot):**

1. Crea una cuenta gratis en [uptimerobot.com](https://uptimerobot.com).
2. **New Monitor → Keyword**. URL: `https://pccoca.com/salud`. Keyword: `UP`, tipo «Keyword exists». Intervalo: 5 minutos.
3. Avisar a tu correo. Si el backend o la base de datos fallan, te llega un correo.

**Si una noche no hubo respaldo (opcional, healthchecks.io):**

1. Crea una cuenta gratis en [healthchecks.io](https://healthchecks.io) y un check: **Period 1 day**, **Grace 2 hours**.
2. Copia su enlace (`https://hc-ping.com/...`) en `AVISO_RESPALDO_URL` del `.env`. Cada respaldo exitoso «avisa»; si un día no llega, te escribe.

## Paso 14. Buzón paola@pccoca.com (gratis)

**Recibir:** Cloudflare → `pccoca.com` → **Email → Email Routing** → activar. **Routing rules → Create address**: `paola` → destino: el Gmail de Paola (le llega un correo para confirmar). Lo mismo para `oscar` si quiere.

**Responder como paola@pccoca.com desde Gmail:** en Gmail → ⚙️ **Ver todos los ajustes → Cuentas → Enviar como → Añadir otra dirección**:

- Nombre: `Paola · PC Coca`, correo: `paola@pccoca.com`, desmarca «Tratar como un alias».
- Servidor SMTP: `smtp.resend.com`, puerto `587`, usuario `resend`, contraseña: una **API key de Resend** (crea una aparte llamada «Gmail Paola»), conexión **TLS**.
- Gmail manda un código a `paola@pccoca.com`; llega a su Gmail por el reenvío. Pégalo y listo.

El plan gratis de Resend permite 100 correos al día entre todos (sistema y buzones): de sobra para PC Coca.

---

## Día a día

### Publicar cambios nuevos

1. En GitHub, PR de `development` → `main` en el repo que cambió, y fusiona.
2. Espera a que «Imagen Docker» termine en verde sobre `main`.
3. En el servidor:

```bash
ssh pccoca@IP-DEL-SERVIDOR
cd /opt/pccoca && ./actualizar.sh
```

Si cambió algo dentro de la carpeta `deploy` (por ejemplo el `docker-compose.yml`), cópiala antes desde tu computadora (tu `.env` no se toca: no está en esa carpeta):

```powershell
scp -r deploy pccoca@IP-DEL-SERVIDOR:/tmp/
```

Y en el servidor, antes de `./actualizar.sh`:

```bash
cp -r /tmp/deploy/. /opt/pccoca/ && chmod +x /opt/pccoca/*.sh && rm -rf /tmp/deploy
```

### Volver a una versión anterior

Cada versión publicada lleva el código del commit de `main` (lo ves en GitHub). En `.env` cambia `VERSION=latest` por ese código y corre `./actualizar.sh`. Para volver a la última: `VERSION=latest`.

### Ver qué pasa

```bash
docker compose ps                       # estado de los 4 programas
docker compose logs --tail=100 backend  # últimos mensajes del backend
tail -n 30 respaldos/respaldo.log       # cómo fueron los respaldos
./restaurar.sh lista                    # respaldos guardados en Backblaze
```

### Restaurar un respaldo

```bash
./restaurar.sh lista          # ver los respaldos (uno por día, 30 días; uno por mes, un año)
./restaurar.sh                # el más reciente
./restaurar.sh 3f2a9c1d       # uno en específico (el ID de la lista)
```

### Si el servidor se pierde, o para mudarse (por ejemplo a Hostinger)

1. Nuevo servidor con **Ubuntu 24.04** (OVHcloud, Contabo, Hostinger KVM o cualquier otro).
2. Pasos **5, 6 y 7** con la IP nueva.
3. En el servidor nuevo, crea un `.env` mínimo con lo que guardaste fuera:

```bash
cd /opt/pccoca
cat > .env <<'FIN'
RESTIC_REPOSITORY=b2:NOMBRE-DEL-BUCKET:pccoca
RESTIC_PASSWORD=la-que-guardaste
B2_ACCOUNT_ID=el-keyID
B2_ACCOUNT_KEY=la-applicationKey
FIN
chmod 600 .env
./restaurar.sh env     # trae el .env completo guardado en el respaldo
./restaurar.sh         # trae la base de datos, las fotos y los archivos
./actualizar.sh
```

4. Si mientras tanto el servidor viejo sigue vivo, apágalo para que no sigan entrando ahí.

### Mantenimiento

- Ubuntu instala solo las actualizaciones de seguridad. Una vez al mes conviene reiniciar el servidor: `sudo reboot` (PC Coca vuelve a arrancar solo).
- El token de GitHub del paso 7: si le pusiste vencimiento, renuévalo antes y repite `docker login ghcr.io`.
