## Why

Hoy el backend deniega cualquier petición a `/api` porque no existe forma de identificarse. La historia
[reinalx/mic-lessoner#9](https://github.com/reinalx/mic-lessoner/issues/9) pide que solo el propietario pueda entrar
y cerrar sesión. Esta subtarea, [reinalx/mic-lessoner#11](https://github.com/reinalx/mic-lessoner/issues/11), aporta
el acceso, la sesión y el propietario autenticado que necesitan el resto de historias del MVP.

Sigue la [propuesta funcional acordada](https://github.com/reinalx/mic-lessoner/issues/9#issuecomment-6149157544): un
único usuario definido en la configuración, sin gestión de usuarios ni perfil; la contraseña se rota cambiando la
configuración y al rotarla se cierran todas las sesiones; la app no muestra el nombre del usuario.

## What Changes

- Contrato OpenAPI del recurso `auth` (API-first, es lo primero que se sube para desbloquear la `[FE]`
  reinalx/spa-lessoner#4):
  - `POST /api/auth/login`: inicia sesión con usuario y contraseña. Devuelve `204`, `401 INVALID_CREDENTIALS`
    genérico o `429 LOGIN_LOCKED` con los segundos que faltan.
  - `POST /api/auth/logout`: cierra la sesión del dispositivo. Siempre `204`, idempotente.
  - `GET /api/auth/me`: dice si hay sesión. `204` con sesión. Sin ella, `401 UNAUTHENTICATED`, o
    `401 SESSION_EXPIRED` si la petición trae una sesión que ya no vale (caducada o cerrada por una rotación).
  - Ninguna respuesta incluye el nombre del usuario.
- Usuario único configurado por variables de entorno (usuario, hash bcrypt e identificador de propietario). No hay
  tabla de usuarios, perfil ni forma de cambiar la contraseña desde la API.
- Rotación de la contraseña por configuración: al arrancar con un hash distinto del del arranque anterior se cierran
  todas las sesiones abiertas, antes de atender ninguna petición.
- Bloqueo del acceso durante 15 minutos tras 5 intentos fallidos seguidos, persistido en PostgreSQL.
- Sesión en cookie `HttpOnly`, `Secure` y `SameSite=Lax`, guardada en PostgreSQL, que caduca tras 30 días sin uso y
  sobrevive a reinicios y despliegues.
- Protección CSRF para SPA: cookie `XSRF-TOKEN` legible y cabecera `X-XSRF-TOKEN` en las peticiones que modifican.
- Toda ruta de `/api` salvo `login` y `logout` exige sesión. Sin ella, `401` en Problem Details con
  `UNAUTHENTICATED` o `SESSION_EXPIRED`. **BREAKING**: hoy responden `403`.
- Puerto `CurrentOwner`, que devuelve el propietario autenticado (`OwnerId`), para que los agregados futuros guarden
  y filtren por `ownerId`.

## Capabilities

### New Capabilities
- `auth`: acceso con credenciales, bloqueo por intentos fallidos, sesión persistente, cierre de sesión, comprobación
  de la sesión, rotación de la contraseña, protección de la API y propietario autenticado.

### Modified Capabilities
<!-- No hay specs previas en openspec/specs/. -->

## Impact

- **API**: `apis/openapi/lessoner/` gana el tag `auth`, tres paths, los esquemas `LoginRequest` y
  `LoginLockedProblem` y los esquemas de seguridad (cookie de sesión y cabecera CSRF). `Problem` documenta el campo
  `details`, que `GlobalExceptionHandler` ya emitía.
- **Módulos**: `domain` (propietario, usuario, intentos de acceso, huella de la contraseña y códigos de error),
  `application` (casos de uso `LogIn`, `LogOut` y `ApplyPasswordRotation`, puertos de salida),
  `infrastructure/lessoner-postgresql` (adaptadores de intentos y de la huella, migraciones), `api-rest`
  (`AuthController`) y `boot` (seguridad, sesión, comprobación de la rotación al arrancar y adaptadores de Spring
  Security y Spring Session).
- **Dependencias**: `spring-session-jdbc` en `boot`.
- **Base de datos**: tablas `login_attempt`, `password_fingerprint`, `spring_session` y `spring_session_attributes`
  en el esquema `lessoner`.
- **Configuración**: variables obligatorias `LESSONER_AUTH_USERNAME`, `LESSONER_AUTH_PASSWORD_HASH` y
  `LESSONER_AUTH_OWNER_ID`, más `LESSONER_SECURE_COOKIES` (por defecto `true`). Sin las obligatorias, la app no
  arranca. Cambiar `LESSONER_AUTH_PASSWORD_HASH` y reiniciar cierra todas las sesiones.
- **SPA**: la `[FE]` reinalx/spa-lessoner#4 consume este contrato tal cual.

## Fuera de alcance

- Gestión de usuarios: alta, varios usuarios, perfil o exponer el nombre del usuario.
- Cambiar o recuperar la contraseña desde la app: se rota por configuración.
- Ver o cerrar desde la app las sesiones de otros dispositivos. Cerrar sesión solo afecta al dispositivo actual; solo
  la rotación cierra todas.
- Limitar peticiones por IP y CAPTCHA.
- Purgar los contadores de intentos antiguos.
- Filtrar datos por propietario en agregados concretos: aún no hay ninguno. Esta subtarea deja `CurrentOwner` listo
  para usarlo.
