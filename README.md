# OpenClash Mihomo Android (`v0.47.110`)

Port nativo para Android de **OpenClash (`0.47.110`)** impulsado por el núcleo oficial **Mihomo (`libmihomo.so`)**, interfaz VPN TUN (`libhev-socks5-tunnel.so` + `MapDNS`), perfiles **REYRE** (`reyre-k.yaml` / `reyre-s.yaml`), bases geográficas (`Country.mmdb` + `GeoSite.dat`) y los tres paneles web integrados **Yacd**, **Metacubexd (MetaXD)** y **Zashboard (Zash)**.

Incluye nodos de ejemplo listos y separados por proveedor en `proxy_provider`:
- **`account-1.yaml` (`Acc1`):** plantillas VLESS (`⚡ Vless-WS-TLS` y `⚡ Vless-Reality` `xtls-rprx-vision`)
- **`account-2.yaml` (`Acc2`):** nodo SSH (`🔐 SSHKIT Singapore 1`, Dropbear puerto `442`) y plantilla VMess

---

## Tabla de contenidos

1. [Arquitectura y puertos](#arquitectura-y-puertos)
2. [Instalación en Android](#instalación-en-android)
3. [Nodos de ejemplo precargados (VLESS y SSH)](#nodos-de-ejemplo-precargados-vless-y-ssh)
4. [Manual de uso por pestañas](#manual-de-uso-por-pestañas)
5. [Modos VPN TUN + Mihomo vs Solo Proxy Local](#modos-vpn-tun--mihomo-vs-solo-proxy-local)
6. [Paneles Web (`YACD`, `MetaXD`, `Zash`)](#paneles-web-yacd-metaxd-zash)
7. [Solución de problemas](#solución-de-problemas)
8. [Compilación desde el código fuente](#compilación-desde-el-código-fuente)
9. [Licencia](#licencia)

---

## Arquitectura y puertos

| Servicio / Archivo | Puerto / Ruta | Descripción |
| --- | --- | --- |
| **Núcleo Mihomo (`libmihomo.so`)** | `127.0.0.1` | Ejecuta el YAML compilado (`runtime_config.yaml`) con Fake-IP y Sniffer |
| **Proxy HTTP** | `7890` | Puerto HTTP clásico de Clash/Mihomo (`Allow LAN` opcional) |
| **Proxy SOCKS5** | `7891` | Entrada SOCKS5 utilizada por la interfaz VPN TUN |
| **Proxy Mixed** | `7893` | Puerto combinado HTTP + SOCKS5 |
| **DNS Mihomo (`fake-ip`)** | `7874` | Resolución DNS (`198.18.0.1/16`) con `8.8.8.8`, `8.8.4.4`, `1.1.1.1` |
| **External Controller API** | `127.0.0.1:9090` | API REST + WebSocket de Mihomo (clave por defecto: `reyre`) |
| **Servidor Dashboards Web** | `127.0.0.1:9091` | Sirve `/yacd/`, `/metacubexd/` y `/zashboard/` localmente sin Internet |
| **VPN TUN (`hev-socks5-tunnel`)** | `172.19.0.1` (MTU `8500`) | Captura todo el tráfico IPv4/UDP/DNS (`MapDNS` `172.19.0.2:53`) |

---

## Instalación en Android

1. Descarga **`OpenClash-0.47.115-Android.apk`** desde la sección **Releases** (`https://github.com/bywarmx/openclash-mihomo-android/releases`).
2. Habilita **Instalar aplicaciones de orígenes desconocidos** en Android si el sistema lo pide e instala el APK (`arm64-v8a`, `armeabi-v7a` y `x86_64` incluidos).
3. Al abrir la app por primera vez, se extraen automáticamente desde `assets/openclash/` las configuraciones `reyre-k.yaml`, `reyre-s.yaml`, `Country.mmdb`, `GeoSite.dat`, `rule_provider/` y `proxy_provider/`.
4. Cuando toques **Iniciar OpenClash** en modo VPN, acepta el permiso de **Solicitud de conexión VPN** y de **Notificaciones** de Android.

---

## Nodos de ejemplo precargados (VLESS y SSH)

Para probar **VLESS** y **SSH** sin armar un perfil desde cero, la app precarga plantillas reales dentro de la carpeta `proxy_provider` (y Mihomo `libmihomo.so` soporta ambos protocolos de forma nativa sin binarios externos):

### 1. VLESS WebSocket + TLS (`proxy_provider/account-1.yaml`)

```yaml
proxies:
- name: ⚡ Vless-WS-TLS
  type: vless
  server: vpn.ejemplo.com
  port: 443
  uuid: 00000000-0000-0000-0000-000000000000
  udp: true
  tls: true
  skip-cert-verify: true
  servername: vpn.ejemplo.com
  client-fingerprint: chrome
  network: ws
  ws-opts:
    path: /ws
    headers:
      Host: cdn.ejemplo.com
```

### 2. VLESS XTLS Vision + Reality (`proxy_provider/account-1.yaml`)

```yaml
proxies:
- name: ⚡ Vless-Reality
  type: vless
  server: reality.ejemplo.com
  port: 443
  uuid: 00000000-0000-0000-0000-000000000000
  network: tcp
  udp: true
  tls: true
  flow: xtls-rprx-vision
  servername: www.cloudflare.com
  client-fingerprint: chrome
  reality-opts:
    public-key: REEMPLAZA_PUBLIC_KEY_REALITY
    short-id: 12345678
```

### 3. SSH Dropbear de ejemplo (`proxy_provider/account-2.yaml`)

```yaml
proxies:
- name: 🔐 SSHKIT Singapore 1
  type: ssh
  server: ssh-sg1.sshkit.org
  port: 442
  username: sshkit-394034313
  password: "123"
```

> Puedes usar cualquier servidor OpenSSH (puerto `22`) o Dropbear (`442`/`443`) cambiando `server`, `port`, `username` y `password` (si la contraseña es solo números, mantenla entre comillas como `"123"` en YAML).

### Cómo editar tu VLESS o SSH paso a paso dentro de la app

1. Entra a la pestaña **Perfiles**.
2. En el selector de categoría superior elige **`proxy_provider`**.
3. Toca **`account-1.yaml`** (o `account-2.yaml`) para abrir el editor integrado (`FileEditorActivity`).
4. Sustituye `server`, `port`, `uuid`/`username`/`password`, `servername`, `Host`/`path` (o `public-key`/`short-id` en Reality) por los datos de tu servidor real y guarda.
5. Si ya habías iniciado la app antes de actualizar y quieres ver los archivos de ejemplo nuevos, ve a **Ajustes → Restaurar IPK 0.47.110**.
6. Regresa a **Estado**, toca **Verificar YAML** (valida sintaxis con `libmihomo.so -t`) y pulsa **Iniciar OpenClash** (o **Reiniciar** si ya estaba activo).

---

## Manual de uso por pestañas

### 1. `Estado`
- **Perfil activo:** cambia rápidamente entre **`reyre-k.yaml`** (14 categorías: Streaming, Games, Sosmed, Ewallet, Facebook, Instagram, Netflix, Spotify, Telegram, TikTok, Vidio, WhatsApp, YouTube) y **`reyre-s.yaml`** (5 categorías compactas) o cualquier `.yaml` que agregues a `config/`.
- **Proxy Mode:** alterna entre **`rule`** (enrutamiento inteligente por reglas), **`global`** (todo por el grupo `GLOBAL`) y **`direct`** (salida directa).
- **Acciones rápidas:**
  - **Iniciar / Detener OpenClash:** levanta `libmihomo.so` + `OpenClashVpnService`.
  - **Reiniciar:** recompila `runtime_config.yaml` y reinicia el túnel limpio.
  - **Limpiar Fake-IP:** vacía la caché DNS Fake-IP mediante `POST /cache/fakeip/flush` en `:9090`.
  - **Verificar YAML:** ejecuta prueba de sintaxis oficial de Mihomo antes de aplicar.
- **Tráfico:** muestra contadores en vivo (`↑ Subida / ↓ Bajada`) y versión del núcleo.

### 2. `Dashboard` (`YACD` · `MetaXD` · `Zash`)
- En la barra superior puedes alternar libremente entre **`YACD`**, **`MetaXD` (Metacubexd)** y **`Zash` (Zashboard)**; cada panel corre en su propia ruta aislada (`/yacd/`, `/metacubexd/`, `/zashboard/`) conectado automáticamente al controlador `127.0.0.1:9090` con el `secret` configurado.
- Desde cualquiera de los tres paneles puedes:
  - Medir latencias reales (`⚡`) y elegir qué proveedor/nodo usa **`🔄 Failover`**, **`1️⃣ Acc1-LB`**, **`2️⃣ Acc2-LB`**, **`🔀 DualNet`** o cada categoría (`🎬 Streaming`, `🎮 Games`, etc.).
  - Inspeccionar conexiones activas y cerradas en **`Connections`** (`DL`, `UL`, `DL Speed`, `UL Speed`, reglas aplicadas).
  - Ver logs y estadísticas globales en vivo.

### 3. `Perfiles`
- Permite navegar y editar directamente los archivos internos de `files/openclash/`:
  - **`config`**: perfiles principales (`reyre-k.yaml`, `reyre-s.yaml`, o crear nuevos `.yaml`).
  - **`proxy_provider`**: proveedores de nodos (`account-1.yaml`, `account-2.yaml`).
  - **`rule_provider`**: listas clásicas de dominios/IPs por servicio (`youtube.yaml`, `netflix.yaml`, `sosmed.yaml`, `games.yaml`, `reject.yaml`, `direct.yaml`, etc.).
  - **`custom` / `overwrite`**: reglas y filtros personalizados del IPK `0.47.110`.

### 4. `Ajustes`
- **Modo de operación:** `VPN TUN + Mihomo` o `Solo Proxy Local`.
- **Dashboard por defecto:** elige si al abrir la app inicia en `yacd`, `metacubexd` o `zashboard`.
- **Puertos y Secret:** personaliza `HTTP (7890)`, `SOCKS (7891)`, `Mixed (7893)`, `DNS (7874)`, `API Controller (9090)`, `Web Dashboard (9091)` y contraseña de API (`reyre`).
- **Opciones avanzadas:** `Sniffer` (HTTP/TLS/QUIC), `DNS personalizado (Fake-IP)`, `Unified Delay`, `TCP Concurrent`, `IPv6` y `Allow LAN`.
- **Restaurar IPK 0.47.110:** restablece todos los archivos base (`config`, `rule_provider`, `proxy_provider`, `GeoSite.dat`, `Country.mmdb`) al estado original de fábrica.

### 5. `Logs`
- Muestra en tiempo real los registros del núcleo Mihomo (`[Mihomo]`), servidor web (`[WebUI]`), compilador YAML (`[Config]`) y servicio VPN (`tun0`).

---

## Modos VPN TUN + Mihomo vs Solo Proxy Local

| Modo | Cómo funciona | Cuándo usarlo |
| --- | --- | --- |
| **`VPN TUN + Mihomo`** *(por defecto)* | Activa la VPN del sistema Android (`tun0` + `hev-socks5-tunnel`) enviando todo el tráfico IPv4 y consultas DNS (`172.19.0.2:53`) por Mihomo `:7891` / `:7874`. | Uso diario para que **todas** las apps del teléfono naveguen protegidas por tus nodos VLESS/Trojan/VMess. |
| **`Solo Proxy Local`** | No crea interfaz VPN (`tun0`), pero mantiene activo **Mihomo** escuchando en los puertos `7890` (HTTP), `7891` (SOCKS5) y `7893` (Mixed). | Para proxificar solo apps individuales o **compartir la conexión por Hotspot / Wi-Fi LAN** hacia una PC activando **Allow LAN** en `Ajustes`. |

---

## Paneles Web (`YACD`, `MetaXD`, `Zash`)

- `LocalDashboardServer` sirve cada interfaz en rutas separadas:
  - `http://127.0.0.1:9091/yacd/?hostname=127.0.0.1&port=9090&secret=reyre`
  - `http://127.0.0.1:9091/metacubexd/#/setup?hostname=127.0.0.1&port=9090&secret=reyre`
  - `http://127.0.0.1:9091/zashboard/#/setup?hostname=127.0.0.1&port=9090&secret=reyre`
- Los Service Workers PWA (`sw.js` / `registerSW.js`) están neutralizados dentro del WebView embebido para evitar cachés cruzados al cambiar entre `YACD`, `MetaXD` y `Zash`.

---

## Solución de problemas

- **No conecta con `⚡ Vless-WS-TLS` / `⚡ Vless-Reality` recién instalado:**
  - Los nodos incluidos en `account-1.yaml` y `account-2.yaml` son **plantillas de ejemplo** (`vpn.ejemplo.com` / `00000000-...`). Edítalos con tu servidor, `uuid`, `servername` y clave real desde **Perfiles → `proxy_provider`**.
- **Error de YAML al iniciar:**
  - Usa **Estado → Verificar YAML** para ver la línea exacta reportada por `libmihomo.so`. Revisa que la indentación use espacios (no tabuladores) y que `port` sea entero.
- **El navegador muestra `API no disponible` al limpiar Fake-IP o abrir Dashboard:**
  - Asegúrate de haber iniciado el servicio desde **Estado → Iniciar OpenClash** y de que coincida el `Secret` (`reyre` por defecto) si el controlador tiene autenticación activada.

---

## Compilación desde el código fuente

Requiere **JDK 17+**, **Android SDK (API 34)** y **Gradle**:

```bash
git clone https://github.com/bywarmx/openclash-mihomo-android.git
cd openclash-mihomo-android
# Si necesitas indicar el SDK manualmente crea local.properties con: sdk.dir=/ruta/a/Android/Sdk
gradle assembleDebug
```

El APK compilado se genera en:
- `app/build/outputs/apk/debug/app-debug.apk`

---

## Licencia

Distribuido bajo licencia **MIT**. Consulta el archivo [LICENSE](LICENSE) para más información.
