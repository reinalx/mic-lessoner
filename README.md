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
export LESSONER_SECURE_COOKIES=false   # solo en local, ver «Acceso y sesión»
java -jar boot/target/lessoner-boot-1.0-SNAPSHOT.jar users add lessoner   # pide la contraseña
java -jar boot/target/lessoner-boot-1.0-SNAPSHOT.jar
```

La API queda en `http://localhost:8080` (cámbialo con `SERVER_PORT`) y el health check en `/actuator/health`.
La base de datos se configura con `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.

## Imagen Docker

Para ejecutar el backend sin instalar Java ni compilar hay una imagen para Intel (`amd64`) y ARM (`arm64`) en
`ghcr.io/reinalx/mic-lessoner`. Cada merge a `main` con la CI en verde publica dos etiquetas: `latest` y el SHA
completo del commit.

Necesita un PostgreSQL, que puede estar vacío: al arrancar crea o actualiza el esquema.

```bash
docker run -d --name lessoner -p 8080:8080 \
  -e DB_URL='jdbc:postgresql://<host>:5432/lessoner?currentSchema=lessoner' \
  -e DB_USERNAME=lessoner -e DB_PASSWORD=<contraseña> \
  ghcr.io/reinalx/mic-lessoner:latest
docker exec -it lessoner java -jar lessoner.jar users add ana   # pide la contraseña
```

| Variable | Por defecto | Contenido |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/lessoner?currentSchema=lessoner` | URL JDBC. Dentro del contenedor, `localhost` es el propio contenedor. |
| `DB_USERNAME` | `lessoner` | Usuario de la base de datos. |
| `DB_PASSWORD` | `lessoner` | Su contraseña. |
| `SERVER_PORT` | `8080` | Puerto del backend. La comprobación de salud de la imagen usa el `8080`: no lo cambies en Docker. |
| `LESSONER_SECURE_COOKIES` | `true` | `false` solo sin HTTPS en local. |
| `JAVA_TOOL_OPTIONS` | | Opciones de la JVM, por ejemplo de memoria. |

Las variables `LESSONER_AUTH_*` solo sirven para [actualizar desde la versión con un único
usuario](#actualizar-desde-la-versión-con-un-único-usuario).

El proceso no se ejecuta como root y Docker marca el contenedor como `healthy` mientras `/actuator/health` responda
bien, incluido el acceso a la base de datos. Detrás de un proxy, el backend usa `X-Forwarded-*` solo si la petición
llega de una red privada.

Para construirla en local:

```bash
./mvnw verify
docker build -t lessoner .
.github/scripts/smoke-test.sh lessoner   # la arranca con un PostgreSQL vacío y la comprueba
```

## Acceso y sesión

Cada persona entra con su usuario y ve solo sus registros. Los usuarios se guardan en la base de datos y los
gestiona, desde la línea de comandos, quien administra la instalación. No hay registro abierto ni endpoints para
ello.

### Usuarios

Con el mismo jar y las mismas variables de base de datos que el servidor, que puede estar en marcha (los cambios se
aplican sin reiniciar):

```bash
java -jar boot/target/lessoner-boot-1.0-SNAPSHOT.jar users add ana
```

| Comando | Qué hace |
|---|---|
| `users list` | Nombre, estado y fecha de alta de cada usuario, separados por tabuladores. |
| `users add <usuario>` | Crea un usuario con su catálogo de etiquetas. |
| `users set-password <usuario>` | Cambia la contraseña, cierra sus sesiones y quita su bloqueo. |
| `users deactivate <usuario>` | Le impide entrar y cierra sus sesiones. Sus registros se conservan. |
| `users reactivate <usuario>` | Le permite entrar de nuevo y quita su bloqueo. |

El nombre se compara sin distinguir mayúsculas ni espacios al principio o al final. La contraseña tiene al menos 8
caracteres y como mucho 72 bytes, y nunca se pasa como argumento: en una terminal se pide dos veces sin mostrarla y,
sin terminal, se lee una línea de la entrada estándar (`users add ana < fichero-con-la-contraseña`; con Docker,
`docker exec -i`).

Terminan con `0` si se han completado, `1` si no se han podido completar y `2` si el uso es incorrecto.

### Actualizar desde la versión con un único usuario

1. Haz una copia de seguridad de la base de datos: la versión anterior no arranca con la base ya migrada.
2. Arranca la versión nueva con las variables `LESSONER_AUTH_*` de siempre, sin cambiar la contraseña a la vez. Si no
   hay usuarios, se crea el tuyo con el mismo identificador: conservas registros, etiquetas y sesiones abiertas.
3. Comprueba que entras y ves tus registros. Las tres variables ya se pueden quitar.

| Variable | Contenido |
|---|---|
| `LESSONER_AUTH_USERNAME` | Solo para importar: nombre del usuario. |
| `LESSONER_AUTH_PASSWORD_HASH` | Solo para importar: hash bcrypt de su contraseña. |
| `LESSONER_AUTH_OWNER_ID` | Solo para importar: UUID con el que están guardados sus registros. No lo cambies. |
| `LESSONER_SECURE_COOKIES` | `true` por defecto. Pon `false` solo en desarrollo local sin HTTPS: Safari no acepta cookies `Secure` en `http://localhost`. |

- Sin usuarios importados, las variables incompletas o no válidas impiden arrancar, y el error indica cuáles.
- Sin usuarios ni variables, pero con registros anteriores, no arranca: defínelas una vez para recuperarlos.
- Con usuarios ya creados se ignoran: cambiar `LESSONER_AUTH_PASSWORD_HASH` no tiene efecto, usa
  `users set-password`.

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
