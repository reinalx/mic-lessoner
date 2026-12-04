# mic-lessoner

[![CI](https://github.com/reinalx/mic-lessoner/actions/workflows/ci.yml/badge.svg)](https://github.com/reinalx/mic-lessoner/actions/workflows/ci.yml)

Backend de **Lessoner**, una app personal para aprender inglés a partir de los errores: registrar lo que se dijo
mal, la forma correcta, la explicación y etiquetas, agruparlo en sesiones de clase y ver métricas de evolución.

- Backlog: [Lessoner Project](https://github.com/users/reinalx/projects/4)
- SPA: [`spa-lessoner`](https://github.com/reinalx/spa-lessoner)
- Cómo trabajamos: [CONTRIBUTING.md](CONTRIBUTING.md)

## Stack

Kotlin + Spring Boot, arquitectura hexagonal con DDD, API-first (OpenAPI) y PostgreSQL.

## Requisitos

- Java 21
- Docker (PostgreSQL en local y Testcontainers en los tests de integración)

Maven no hace falta: se usa el wrapper `./mvnw`. El build resuelve las dependencias directamente desde Maven
Central (`.mvn/settings.xml`), aunque tengas un mirror corporativo en `~/.m2/settings.xml`.

## Arrancar en local

```bash
docker compose -f boot/src/test/resources/compose/docker-compose.yml up -d   # PostgreSQL en localhost:5432
./mvnw install -DskipTests
export LESSONER_AUTH_USERNAME=lessoner
export LESSONER_AUTH_PASSWORD_HASH='<hash bcrypt>'
export LESSONER_AUTH_OWNER_ID=$(uuidgen | tr 'A-Z' 'a-z')
export LESSONER_SECURE_COOKIES=false   # solo en local, ver «Acceso y sesión»
java -jar boot/target/lessoner-boot-1.0-SNAPSHOT.jar
```

La API queda en `http://localhost:8080` (cámbialo con `SERVER_PORT`) y el health check en `/actuator/health`.
La base de datos se configura con `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.

## Acceso y sesión

Lessoner tiene un único usuario, definido por variables de entorno. Sin las tres obligatorias la aplicación no
arranca y el error indica cuál falta o no es válida.

| Variable | Contenido |
|---|---|
| `LESSONER_AUTH_USERNAME` | Usuario. Se compara sin distinguir mayúsculas ni espacios al principio o al final. |
| `LESSONER_AUTH_PASSWORD_HASH` | Hash bcrypt de la contraseña (de hasta 72 bytes). |
| `LESSONER_AUTH_OWNER_ID` | UUID del propietario. Es estable: los datos futuros guardan este `ownerId`. No lo cambies. |
| `LESSONER_SECURE_COOKIES` | `true` por defecto. Pon `false` solo en desarrollo local sin HTTPS: Safari no acepta cookies `Secure` en `http://localhost`. |

Generar el hash y el identificador:

```bash
htpasswd -bnBC 10 "" 'mi-contraseña' | tr -d ':\n'   # hash bcrypt (también sirve cualquier otro generador de bcrypt)
uuidgen | tr 'A-Z' 'a-z'                              # LESSONER_AUTH_OWNER_ID
```

El hash lleva `$`: entre comillas simples en el shell y duplicado (`$$`) en un fichero `.env` o de Docker Compose.

**Rotar la contraseña**: genera un hash nuevo, cambia `LESSONER_AUTH_PASSWORD_HASH` y reinicia. Al arrancar con un hash
distinto del anterior se cierran todas las sesiones de todos los dispositivos, y hay que volver a entrar. Cualquier
hash distinto cuenta, aunque sea de la misma contraseña. Cambiar solo el usuario no cierra sesiones. No hay endpoint
para cambiar la contraseña.

Cómo funciona, para quien consuma la API:

- `POST /api/auth/login` (`204`), `POST /api/auth/logout` (`204`) y `GET /api/auth/me` (`204` si hay sesión). Toda la
  demás `/api` exige sesión y responde `401` en Problem Details (`UNAUTHENTICATED`, o `SESSION_EXPIRED` si la cookie
  de la petición ya no vale).
- Tras 5 intentos fallidos seguidos de un usuario, `429 LOGIN_LOCKED` durante 15 minutos con
  `details.retryAfterSeconds`.
- La sesión es la cookie `SESSION` (`HttpOnly`, `Secure`, `SameSite=Lax`), guardada en PostgreSQL: sobrevive a
  reinicios y caduca a los 30 días sin uso.
- CSRF: el backend deja la cookie `XSRF-TOKEN` y toda petición `POST`, `PUT`, `PATCH` o `DELETE` (también `login` y
  `logout`) debe enviar su valor en la cabecera `X-XSRF-TOKEN`; si no, `403 ACCESS_DENIED`.

Probar con `curl` (con `LESSONER_SECURE_COOKIES=false`):

```bash
curl -s -c jar -o /dev/null localhost:8080/api/auth/me                    # deja la cookie XSRF-TOKEN
TOKEN=$(awk '$6=="XSRF-TOKEN"{print $7}' jar)
curl -s -b jar -c jar -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
  -d '{"username":"lessoner","password":"mi-contraseña"}' -w '%{http_code}\n' localhost:8080/api/auth/login   # 204
curl -s -b jar -w '%{http_code}\n' localhost:8080/api/auth/me                                              # 204
```

## Base de datos y migraciones

El esquema `lessoner` es de Flyway: se crea al arrancar y se le aplican las migraciones de
`infrastructure/lessoner-postgresql/src/main/resources/db/migration`. Hibernate solo valida que las entidades
encajen con él (`ddl-auto: validate`); nunca lo modifica.

- Nombre: `V<AAAAMMDDHHmm>__<descripcion>.sql`, por ejemplo `V202610121830__create_entries.sql`. La marca de
  tiempo evita choques entre ramas que se trabajan en paralelo.
- Si al hacer rebase ya hay en `main` una migración posterior a la tuya, actualiza la marca de tiempo de la tuya.
- Una migración publicada no se edita: los cambios van en una migración nueva.

## Tests

```bash
./mvnw verify
```

Unitarios, integración con Testcontainers, Spotless/ktlint (incluidas las reglas de `ktlint-rules`) e informe de
cobertura de JaCoCo en `jacoco-report-aggregate/target/site/jacoco-aggregate/`.

## Herramientas para agentes

- **OpenSpec** (`openspec/`): specs y changes del proyecto. Ver CLAUDE.md.
- **OpenLore**: índice local del código para Claude Code. Se instala en cada máquina y no se versiona:
  `openlore install --agent claude-code --repo-only`. Después, mueve los hooks `SessionStart` y
  `UserPromptSubmit` que añade a `.claude/settings.json` a `.claude/settings.local.json`, porque llevan rutas de
  tu máquina.

## Licencia

[PolyForm Noncommercial 1.0.0](LICENSE.md): puedes ver, usar, modificar y compartir el código para fines no comerciales. El uso comercial no está permitido.
