## Why

Para que cada uno aloje su Lessoner con Docker Compose (reinalx/ops-lessoner#17) hace falta una imagen del backend ya
hecha. Hoy arrancarlo exige Java 21, el código y compilar.

Issue: reinalx/mic-lessoner#80. Es una tarea de la épica reinalx/mic-lessoner#78, sin historia de usuario ni diseño: no
cambia nada de lo que se ve en la app.

## What Changes

- Imagen Docker del backend para Intel (`amd64`) y ARM (`arm64`), que se ejecuta sin privilegios de root y con
  comprobación de salud.
- Cada merge a `main` con la CI en verde la publica en `ghcr.io/reinalx/mic-lessoner`, con las etiquetas `latest` y el
  commit.
- La CI arranca la imagen con un PostgreSQL vacío, en Intel y en ARM, en cada PR y antes de publicar.
- Detrás de un proxy, el backend usa la dirección y el protocolo con los que entró el usuario. Hoy genera direcciones
  `http://` aunque se entre por HTTPS.
- README con las variables de entorno y el uso de la imagen, incluido el comando `users`.

## Capabilities

### New Capabilities

- `container-image`: qué ofrece la imagen del backend, cómo se configura y cuándo se publica.

### Modified Capabilities

Ninguna.

## Impact

- Nuevos: `Dockerfile`, `.dockerignore` y `.github/scripts/smoke-test.sh`.
- Cambian: `.github/workflows/ci.yml`, `application.yml` (una línea) y `README.md`.
- No cambian el contrato de la API, la base de datos ni el arranque en local.
- **Paso manual del usuario, una sola vez**: tras la primera publicación, hacer público el paquete en GitHub. Nace privado
  y no se puede volver atrás.
- Parte de reinalx/mic-lessoner#176 (reinalx/mic-lessoner#179), que sustituye las variables de credenciales por usuarios en
  la base de datos. Si aún no está en `main`, esta PR se apila encima.

**Fuera de alcance:** la imagen de la SPA (reinalx/spa-lessoner#26), Docker Compose y Tailscale (reinalx/mic-lessoner#177),
el instalador (reinalx/mic-lessoner#178) y desplegar en ningún servidor.
