## Why

Lessoner solo admite un usuario, definido por variables de entorno. La épica
[reinalx/mic-lessoner#78](https://github.com/reinalx/mic-lessoner/issues/78) quiere que cada uno aloje su propia
instalación y la comparta con quien quiera, así que hacen falta varios usuarios, cada uno con sus datos. Esta tarea,
[reinalx/mic-lessoner#176](https://github.com/reinalx/mic-lessoner/issues/176), no cuelga de una historia: es una tarea
de la épica. La necesita el instalador ([#178](https://github.com/reinalx/mic-lessoner/issues/178)), que crea el primer
usuario.

Los datos ya se guardan y se filtran por propietario. Lo que falta está en el acceso, en la gestión de los usuarios y en
el catálogo inicial de etiquetas, que hoy solo se crea para el usuario configurado.

## What Changes

- Los usuarios se guardan en la base de datos: nombre, hash de la contraseña, si está activo y su identificador de
  propietario.
- Comandos de administración en la misma aplicación: `users add`, `users list`, `users set-password`, `users deactivate` y
  `users reactivate`. La contraseña se pide por la entrada estándar.
- Un usuario nuevo tiene su catálogo inicial de etiquetas desde el primer acceso.
- Cambiar la contraseña o desactivar a un usuario cierra solo sus sesiones.
- El usuario único de una instalación actual se importa al arrancar, con el mismo identificador, y conserva sus registros y
  sus sesiones.
- **BREAKING** (operación): tras la importación, las variables `LESSONER_AUTH_*` se ignoran. La contraseña deja de rotarse
  cambiando `LESSONER_AUTH_PASSWORD_HASH`: se usa `users set-password`.
- **BREAKING** (operación): la aplicación arranca también sin esas variables. Sin usuarios, nadie puede entrar hasta crear
  uno.
- El contrato de `/api/auth` no cambia, así que la SPA sigue funcionando igual.

Fuera de alcance:
- Pantalla de usuarios, cambio de contraseña desde la app, registro abierto, roles y recuperación por correo.
- Renombrar o borrar usuarios y sus datos. Desactivar impide entrar y conserva los registros.
- El comando `lessoner users`, que envuelve a estos (reinalx/mic-lessoner#178), y la imagen Docker
  (reinalx/mic-lessoner#80).
- Borradores sin guardar en la SPA, que se quedan en el navegador y los vería otro usuario del mismo dispositivo. Es de
  `spa-lessoner`.

## Capabilities

### New Capabilities
- `users`: gestión de los usuarios de una instalación desde la línea de comandos, importación del usuario único anterior y
  aislamiento de los datos de cada uno.

### Modified Capabilities
- `auth`: el acceso comprueba los usuarios guardados en vez del configurado; un usuario desactivado no entra; desaparece la
  rotación de la contraseña por configuración; el propietario de la sesión es el del usuario que entra.
- `tags`: el catálogo inicial se crea con cada usuario nuevo, no solo al desplegar.

## Impact

- **API**: ninguna. No cambian ni `apis/openapi/lessoner/` ni `api-rest`.
- **Módulos**: `domain` (usuario y contraseña), `application` (casos de uso y puertos), `infrastructure/lessoner-postgresql`
  (tabla y adaptador) y `boot` (verificación de credenciales, comandos e importación).
- **Base de datos**: tabla nueva `app_user`; se elimina `password_fingerprint`, que deja de usarse.
- **Configuración**: `LESSONER_AUTH_USERNAME`, `LESSONER_AUTH_PASSWORD_HASH` y `LESSONER_AUTH_OWNER_ID` pasan a ser
  opcionales y solo sirven para importar.
- **Dependencias**: ninguna nueva.
- **`ops-lessoner`**: `make env` y `make back` siguen funcionando gracias a la importación. El comentario del `Makefile`
  que explica cómo cambiar la contraseña queda obsoleto; se corrige en reinalx/mic-lessoner#178.
