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
java -jar boot/target/lessoner-boot-1.0-SNAPSHOT.jar
```

La API queda en `http://localhost:8080` (cámbialo con `SERVER_PORT`) y el health check en `/actuator/health`.
La base de datos se configura con `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.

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
