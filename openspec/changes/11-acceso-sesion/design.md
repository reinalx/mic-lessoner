## Context

- `boot/.../auth/SecurityConfig.kt` solo deja pasar `/actuator/health` y deniega lo demás (`denyAll` → `403`). Tiene
  `@Profile("!it")`, pero ningún test activa el perfil `it`, y `ItSecurityConfig` (de test) no lo importa nadie.
- La API está vacía (`paths: {}`). `GlobalExceptionHandler` (`api-rest/.../errors`) convierte `FunctionalException`
  en Problem Details con `code` y, si los hay, `details`.
- `ErrorCode` solo tiene `RESOURCE_NOT_FOUND`. En `db/migration` aún no hay migraciones.
- Spring Boot 3.5.7 trae Spring Security 6.5, sin el atajo `csrf.spa()` (llega en la 7), y `api-rest` no depende de
  Spring Security.
- Los IT comparten contexto y contenedor de PostgreSQL. El `DataSource` de Testcontainers no fija `currentSchema`, así
  que el SQL sin esquema no apunta a `lessoner`.
- Propuesta funcional acordada (reinalx/mic-lessoner#9): un único usuario definido en la configuración, sin perfil ni
  nombre visible; la contraseña se rota cambiando la configuración y al rotarla se cierran todas las sesiones; la
  sesión caducada o cerrada por la rotación lleva al acceso con aviso.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato `auth`, del que depende la `[FE]`.
- Que las reglas (bloqueo, normalización del usuario, cuándo hay rotación) vivan en `domain` y se prueben sin Spring.
- Que la mecánica de Spring Security y Spring Session quede en `boot`, detrás de puertos de `application`.
- Que la SPA pueda distinguir «no hay sesión» de «tu sesión ha terminado», para avisar al usuario.

**Non-Goals:**
- Un módulo nuevo de seguridad: `boot` ya es donde vive la seguridad (ver CLAUDE.md).
- Autenticación stateless (JWT) o con proveedores externos.
- Exponer datos del usuario: la SPA solo necesita saber si hay sesión.

## Decisions

### 1. Contrato de API (`apis/openapi/lessoner/`)

Tag `auth` (genera `AuthApi`). Un fichero por path en `v1/services/auth/` (`login.yml`, `logout.yml`, `me.yml`) y
los esquemas en `v1/components/auth/components.yml`.

| Operación | `operationId` | Petición | Respuestas |
|---|---|---|---|
| `POST /api/auth/login` | `logIn` | `LoginRequest` | `204` · `400 BadRequest` (`VALIDATION_ERROR`) · `401 Unauthorized` (`INVALID_CREDENTIALS`) · `403 Forbidden` (`ACCESS_DENIED`, CSRF) · `429` `LoginLockedProblem` (`LOGIN_LOCKED`) · `500` |
| `POST /api/auth/logout` | `logOut` | — | `204` · `403 Forbidden` (`ACCESS_DENIED`, CSRF) · `500` |
| `GET /api/auth/me` | `checkSession` | — | `204` · `401 Unauthorized` (`UNAUTHENTICATED` o `SESSION_EXPIRED`) · `500` |

```yaml
LoginRequest:
  type: object
  required: [username, password]
  properties:
    username: { type: string, minLength: 1, maxLength: 100, example: lessoner }
    password: { type: string, format: password, minLength: 1, maxLength: 72 }
LoginLockedProblem:
  allOf:
    - $ref: '../errors/components.yml#/components/schemas/Problem'
    - type: object
      required: [details]
      properties:
        details:
          type: object
          required: [retryAfterSeconds]
          properties:
            retryAfterSeconds: { type: integer, format: int32, minimum: 1, example: 900 }
```

- Sin esquema `CurrentUser`: `login` y `me` responden `204` sin cuerpo. La SPA solo necesita saber si hay sesión, y
  así ninguna respuesta expone el nombre del usuario. `GET /api/auth/me` conserva la ruta acordada.
- `Problem` gana `details` (objeto libre, opcional), que el handler ya emitía con `FunctionalException(error, details)`.
- La respuesta `Unauthorized` de `errors/components.yml` documenta los dos códigos posibles de una petición sin sesión
  válida: `UNAUTHENTICATED` (no trae sesión) y `SESSION_EXPIRED` (trae una que ya no vale).
- Esquemas de seguridad, solo documentales (el generador `kotlin-spring` con `interfaceOnly` los ignora):
  `sessionCookie` (`apiKey` en la cookie `SESSION`) y `csrfHeader` (`apiKey` en la cabecera `X-XSRF-TOKEN`).
  `security` global `[sessionCookie]`. `login` y `logout` declaran solo `[csrfHeader]`. Las futuras operaciones que
  modifiquen declararán `[sessionCookie, csrfHeader]`. El CSRF no se modela como parámetro: así no aparece en las
  firmas generadas ni obliga a la SPA a pasarlo a mano.
- Nuevos `ErrorCode`: `INVALID_CREDENTIALS(401)`, `LOGIN_LOCKED(429)`, `UNAUTHENTICATED(401)`,
  `SESSION_EXPIRED(401)` y `ACCESS_DENIED(403)`. El `detail` va en inglés, como el resto. La SPA traduce por `code`.

### 2. Usuario único por configuración

`@ConfigurationProperties("lessoner.auth")` validadas al arrancar: `username` (`LESSONER_AUTH_USERNAME`),
`password-hash` (`LESSONER_AUTH_PASSWORD_HASH`, bcrypt `$2a/$2b/$2y$`) y `owner-id` (`LESSONER_AUTH_OWNER_ID`, UUID).
No tienen valor por defecto: sin ellas la app no arranca. El identificador de propietario se configura y no se deriva
del usuario, para que cambiar el nombre no deje huérfanos los datos y para poder pasar a multiusuario insertando ese
mismo id en una futura tabla de usuarios. Se excluye la autoconfiguración `UserDetailsServiceAutoConfiguration` para
que Boot no genere un usuario con contraseña aleatoria. No hay endpoint para cambiar la contraseña.

### 3. Rotación de la contraseña: cierre de todas las sesiones al arrancar

La contraseña se rota cambiando `LESSONER_AUTH_PASSWORD_HASH` y reiniciando. Como Spring Session JDBC conserva las
sesiones entre despliegues, el backend tiene que cerrarlas él:

- `domain/auth/PasswordFingerprint`: SHA-256 en hexadecimal del hash configurado. Se guarda la huella y no el hash,
  para no dejar una copia del bcrypt en la base de datos.
- Tabla `password_fingerprint`: `owner_id uuid primary key`, `fingerprint char(64) not null` y
  `updated_at timestamptz not null`. Va por propietario, como el resto de datos.
- Caso de uso `ApplyPasswordRotation(ownerId, fingerprint)`, en una transacción: si no hay huella guardada o es
  distinta, cierra **todas** las sesiones (`SessionStore.closeAll()`, que borra las filas de `spring_session`; sus
  atributos se borran en cascada) y guarda la nueva huella. Registra en `INFO` cuántas sesiones ha cerrado. Si la
  huella coincide, no hace nada.
- Se ejecuta desde `boot` en `PasswordRotationCheck`, un `SmartInitializingSingleton`: corre tras Flyway y antes de que
  el servidor web acepte peticiones, así que ninguna petición llega a usar una sesión anterior a la rotación. Si
  falla, la app no arranca. Un `ApplicationRunner` correría con el servidor ya escuchando.
- Cualquier cambio de `LESSONER_AUTH_PASSWORD_HASH` cuenta como rotación, aunque se genere de la misma contraseña
  (bcrypt usa sal). Cambiar solo el usuario no cierra sesiones: no es lo acordado y el propietario sigue siendo el
  mismo.
- Se cierran todas las sesiones, no solo las del propietario: es lo acordado y, con un único usuario, son las mismas.

Alternativas descartadas:
- Guardar la huella en cada sesión y comprobarla en cada petición: no borra las sesiones (siguen en la tabla hasta
  caducar), añade trabajo a cada petición y lo acordado es cerrarlas al arrancar.
- Comparar el hash directamente: obligaría a guardarlo en la base de datos.

### 4. Sesión que ya no vale: `SESSION_EXPIRED`

Para que la SPA avise de que la sesión ha caducado o se ha cerrado por una rotación también al abrir la app (no solo
con la app abierta), el `401` distingue dos casos:

- La petición trae una cookie `SESSION` cuyo id ya no existe o ha caducado (`requestedSessionId != null` y
  `!isRequestedSessionIdValid`, que Spring Session resuelve): `401 SESSION_EXPIRED`, y la respuesta expira la cookie
  con el `CookieSerializer` para que la siguiente petición ya sea `UNAUTHENTICATED` y el aviso no se repita.
- No trae sesión: `401 UNAUTHENTICATED`.

Lo decide el punto de entrada de autenticación (§7). El cierre de sesión también expira siempre la cookie, haya
sesión o no, para que una cookie de una sesión ya cerrada no dé después un `SESSION_EXPIRED` engañoso.

### 5. Capas

- `domain`
  - `owner/OwnerId` (UUID) y `auth/Username`: recorta los espacios, pasa a minúsculas y no admite vacío ni más de 100
    caracteres.
  - `auth/LoginAttempts`, el agregado del contador por usuario: `failedAttempts`, `lockedUntil`, `isLocked(now)`,
    `retryAfter(now)`, `registerFailure(now)` (si el bloqueo anterior ha vencido, reinicia; al llegar a 5, bloquea 15
    minutos) y `registerSuccess()`. Las constantes del límite y la duración viven aquí.
  - `auth/PasswordFingerprint` (§3) y los nuevos `ErrorCode`.
- `application`
  - `ports/input/commands/login`: `LogInCommand(username, password)`, `LogInUseCase` y `LogInHandler`.
  - `ports/input/commands/logout`: `LogOutCommand`, `LogOutUseCase` y `LogOutHandler`.
  - `ports/input/commands/passwordrotation`: `ApplyPasswordRotationCommand(ownerId, fingerprint)`,
    `ApplyPasswordRotationUseCase` y `ApplyPasswordRotationHandler`.
  - `ports/output/auth`: `LoginAttemptsRepository` (`lockFor(username)` y `save`), `CredentialsVerifier`
    (`verify(username, password): OwnerId?`), `AuthSession` (`start(ownerId)` y `end()`),
    `PasswordFingerprintRepository` (`find(ownerId)` y `save`) y `SessionStore` (`closeAll(): Int`).
  - `ports/output/owner`: `CurrentOwner` (`get(): OwnerId`). La issue lo llama «puerto de dominio». Siguiendo la
    arquitectura del repo, el puerto vive en `application` y el dominio aporta `OwnerId`.
- `infrastructure/lessoner-postgresql`: `LoginAttemptsDb` y `PasswordFingerprintDb`, sus mappers MapStruct,
  repositorios Spring Data y adaptadores de `LoginAttemptsRepository` y `PasswordFingerprintRepository`.
- `api-rest`: `AuthController` implementa `AuthApi`, con su mapper REST (`LoginRequest` → `LogInCommand`). No
  depende de Spring Security. `checkSession` solo responde `204`: si la petición llega al controlador es que hay
  sesión, porque la regla «`/api` exige sesión» responde `401` antes, así que no necesita caso de uso.
- `boot` (`auth`): `SecurityConfig`, propiedades, `PasswordRotationCheck` y adaptadores de `CredentialsVerifier`,
  `AuthSession`, `SessionStore` y `CurrentOwner` sobre Spring Security y Spring Session, más el punto de entrada y el
  manejador de acceso denegado, que escriben Problem Details.

Alternativa descartada: un filtro de login de Spring Security (`AbstractAuthenticationProcessingFilter`). Gestiona
solo la sesión, pero salta el contrato generado y los casos de uso que pide la definición de hecho, y el bloqueo
acabaría repartido entre manejadores de éxito y fallo.

### 6. Flujo de `LogIn`

`LogInHandler`, en una transacción con `noRollbackFor = FunctionalException` (si no, el fallo que se lanza desharía
el incremento del contador):

1. `attempts = loginAttemptsRepository.lockFor(username)`: crea la fila si no existe (`INSERT … ON CONFLICT DO
   NOTHING`) y la bloquea (`SELECT … FOR UPDATE`) hasta el final de la transacción. Así los intentos concurrentes del
   mismo usuario se evalúan de uno en uno y no pueden superar el límite.
2. Si `attempts.isLocked(now)`, lanza `LOGIN_LOCKED` con `retryAfterSeconds` sin comprobar credenciales.
3. `credentialsVerifier.verify(...)`. El adaptador ejecuta siempre `BCryptPasswordEncoder.matches` contra el hash
   configurado, aunque el usuario no coincida, y compara el usuario normalizado en tiempo constante. Así no hay
   diferencias de tiempo. Si el codificador rechaza la contraseña (p. ej. más de 72 bytes en UTF-8), cuenta como
   credenciales incorrectas.
4. Si falla: `registerFailure(now)` y `save`. Si con ese fallo queda bloqueado, lanza `LOGIN_LOCKED`. Si no, lanza
   `INVALID_CREDENTIALS`. Los fallos y bloqueos se registran en el log en `WARN`, sin la contraseña.
5. Si acierta: `registerSuccess()`, `save` y `authSession.start(ownerId)`. El controlador responde `204`.

El reloj es un `java.time.Clock` inyectado (bean `Clock.systemUTC()` en `boot`), para probar el vencimiento del
bloqueo.

Tabla `login_attempt`: `username varchar(100) primary key`, `failed_attempts integer not null default 0`,
`locked_until timestamptz null` y `updated_at timestamptz not null`. No guarda `ownerId`, porque registra lo que se
teclea antes de autenticarse, exista ese usuario o no.

Alternativas descartadas para la clave del bloqueo:
- Contador global: cualquiera podría bloquear al propietario sin saber su usuario.
- Por IP: poco fiable detrás de proxies y fácil de esquivar rotando IP.

Contar por usuario normalizado no revela si el usuario existe, porque cualquier usuario se bloquea igual.

### 7. Sesión persistente con Spring Session JDBC (en lugar del *remember-me* de Spring Security)

La issue habla de *remember-me* de 30 días. Lo que pide la historia es que la sesión dure hasta cerrarla o hasta 30
días sin uso. Se cumple mejor con la sesión HTTP guardada en PostgreSQL:

- `spring-session-jdbc` con `spring.session.timeout: 30d` (inactividad), `spring.session.jdbc.table-name:
  lessoner.spring_session` (con esquema, por el `currentSchema` de los IT) y `initialize-schema: never`. Las tablas
  salen de una migración Flyway que copia el `schema-postgresql.sql` de Spring Session.
- Cookie `SESSION`: `server.servlet.session.cookie.*` con `http-only: true`, `secure: ${LESSONER_SECURE_COOKIES:true}`,
  `same-site: lax` y `max-age: 30d`. Spring Session solo reescribe la cookie cuando cambia el id, así que un filtro
  pequeño (`SessionCookieRenewalFilter`) la vuelve a escribir con el `CookieSerializer` en cada petición con sesión
  válida. Así la caducidad del navegador también se desliza.
- `AuthSession.start`: crea el `SecurityContext` con un `UsernamePasswordAuthenticationToken` autenticado, cuyo
  principal es `OwnerPrincipal(ownerId)`: serializable, porque se guarda en la sesión, e implementa
  `java.security.Principal` con el `ownerId` como nombre, para que el índice de Spring Session no guarde el usuario.
  Aplica la estrategia de sesión (`ChangeSessionIdAuthenticationStrategy` y `CsrfAuthenticationStrategy`) y lo guarda
  con `HttpSessionSecurityContextRepository`. Toma la petición y la respuesta de `RequestContextHolder`.
- `AuthSession.end`: `SecurityContextLogoutHandler` (invalida la sesión) y `CsrfLogoutHandler`, y expira la cookie
  `SESSION` siempre (§4). Solo afecta a la sesión del dispositivo.
- `SessionStore.closeAll`: `DELETE FROM lessoner.spring_session` con `JdbcTemplate`. Spring Session no ofrece un
  borrado masivo y su esquema borra los atributos en cascada.

Alternativas descartadas:
- `PersistentTokenBasedRememberMeServices`: rota el token en cada autologin. Con peticiones en paralelo (las
  recargas de TanStack Query al volver a la app) la segunda presenta el token viejo, salta `CookieTheftException` y
  se borran todos los tokens del usuario. Además, por defecto su `logout` cierra todos los dispositivos, y la
  caducidad solo se desliza en cada autologin. Arreglarlo exige reescribir buena parte de la clase.
- `TokenBasedRememberMeServices`: la caducidad es fija desde el login, no por inactividad.
- Sesiones en memoria de 30 días: se pierden en cada despliegue.

### 8. Seguridad HTTP (`SecurityConfig`)

- Reglas: `/actuator/health` y `POST /api/auth/{login,logout}` públicos, `/api/**` autenticado y el resto `denyAll`.
- `exceptionHandling`: el punto de entrada responde `401` (`UNAUTHENTICATED` o `SESSION_EXPIRED`, §4) y el manejador
  de acceso denegado `403` (`ACCESS_DENIED`), los dos en Problem Details (`application/problem+json`) escritos con el
  `ObjectMapper` de la app, porque estos errores ocurren antes del `DispatcherServlet` y no pasan por
  `GlobalExceptionHandler`.
- CSRF para SPA, la receta de la documentación de Spring Security 6.5:
  `CookieCsrfTokenRepository.withHttpOnlyFalse()`, con `Secure` y `SameSite=Lax` mediante `setCookieCustomizer`, un
  `SpaCsrfTokenRequestHandler` (acepta el token en claro en la cabecera y conserva la protección BREACH) y un
  `CsrfCookieFilter` que carga el token en cada petición para que la cookie exista desde el primer `GET
  /api/auth/me`.
- `requestCache` nulo (una API no redirige tras el login) y sin `formLogin`, `httpBasic` ni el `logout` del DSL: esos
  endpoints son del controlador.
- Se quita `@Profile("!it")`: los IT prueban la seguridad real. Se elimina `ItSecurityConfig`, que no usa nadie.

## Risks / Trade-offs

- [Cookies `Secure` en `http://localhost`] Chrome y Firefox las aceptan en localhost, pero Safari puede no hacerlo.
  → `LESSONER_SECURE_COOKIES=false` solo para desarrollo local, documentado en el README.
- [El hash bcrypt contiene `$`] En ficheros `.env` o Compose hay que escaparlo. → El README explica cómo generarlo y
  escaparlo.
- [Regenerar el hash de la misma contraseña cierra las sesiones] bcrypt usa sal, así que la huella cambia. → Es el
  comportamiento esperado al tocar la variable, y el README lo explica.
- [Primer arranque con esta versión] No hay huella guardada, así que se cierran las sesiones, que todavía no existen.
- [Una escritura en BD por petición] Spring Session actualiza `last_access_time` en cada petición autenticada. Con un
  único usuario es despreciable.
- [Principal serializado en la sesión] Un cambio incompatible en `OwnerPrincipal` invalidaría las sesiones guardadas.
  → `serialVersionUID` fijo y clase mínima (un campo). Si aun así cambia, el efecto es volver a iniciar sesión.
- [Contadores de usuarios inventados] Cada usuario que alguien pruebe deja una fila en `login_attempt`. Para una app
  personal es asumible. La purga queda fuera de alcance.
- [IT con estado compartido] El bloqueo, las sesiones y la huella persisten entre tests del mismo contexto. → Los IT de
  auth vacían `login_attempt` y `spring_session` antes de cada test, y los de rotación restauran la huella del hash de
  prueba al terminar.
- [**BREAKING** `403` → `401`] Las rutas de `/api` sin sesión pasan de `403` a `401`. Ningún cliente depende aún de
  ello. Se actualiza `ApplicationIT`.

## Migration Plan

1. Configurar `LESSONER_AUTH_USERNAME`, `LESSONER_AUTH_PASSWORD_HASH` y `LESSONER_AUTH_OWNER_ID` en cada entorno
   antes de desplegar, porque sin ellas la app no arranca.
2. Flyway crea `login_attempt`, `password_fingerprint` y las tablas de Spring Session al arrancar, y la comprobación
   de rotación guarda la primera huella.
3. Para rotar la contraseña: generar un hash bcrypt nuevo, cambiar `LESSONER_AUTH_PASSWORD_HASH` y reiniciar. Todas
   las sesiones se cierran y hay que volver a entrar en cada dispositivo.
4. Marcha atrás: revertir el despliegue. Las tablas nuevas no afectan a la versión anterior.
