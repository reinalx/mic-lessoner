## Why

La historia [reinalx/mic-lessoner#16](https://github.com/reinalx/mic-lessoner/issues/16) pide ver, dentro de la clase en
curso, lo que se va apuntando (lo más reciente arriba y cuántos errores y mejoras se llevan) y que todo lo que se
registre mientras la clase está en curso quede en ella, desde cualquier pantalla. Hoy las entradas
([#28](https://github.com/reinalx/mic-lessoner/issues/28)) y las clases
([#15](https://github.com/reinalx/mic-lessoner/issues/15)) no se relacionan. Esta subtarea,
[reinalx/mic-lessoner#18](https://github.com/reinalx/mic-lessoner/issues/18), las une en el backend y publica la
consulta que necesita la `[FE]` [reinalx/spa-lessoner#6](https://github.com/reinalx/spa-lessoner/issues/6).

Sigue las decisiones aprobadas en [#17](https://github.com/reinalx/mic-lessoner/issues/17) (pantalla de la clase en
curso y contadores) y en [#76](https://github.com/reinalx/mic-lessoner/issues/76): mientras haya una clase en curso,
toda entrada que se apunte va a ella, sin elegir.

## What Changes

- **Asociación automática en el servidor:** al registrar una entrada con `POST /api/entries`, si el propietario tiene
  una clase en curso, la entrada queda en ella. La petición no cambia: el cliente no envía la clase. Así la regla
  «siempre a la clase en curso, sin elección» se cumple igual desde cualquier pantalla y cualquier dispositivo, aunque
  la SPA tenga en caché una clase que ya no está en curso.
- `Entry` gana `classSessionId` (UUID o `null`) en la respuesta, como preveía el §6 del design de `28-registro-rapido`.
  Es un campo nuevo de la respuesta: no rompe a los clientes.
- Nueva consulta `GET /api/class-sessions/{id}/entries` (API-first, primer commit tras el change; desbloquea la `[FE]`):
  todas las entradas de una clase del propietario, la más reciente arriba, con `errorCount` e `improvementCount`.
  Sirve para la clase en curso y para una finalizada, que reutilizarán #19 y #22. `404 RESOURCE_NOT_FOUND` si la clase
  no existe o es de otro propietario.
- **Contadores preparados para el tipo:** hasta que exista el tipo de entrada
  ([#29](https://github.com/reinalx/mic-lessoner/issues/29) / [#31](https://github.com/reinalx/mic-lessoner/issues/31)),
  toda entrada cuenta como error y `improvementCount` vale `0`. La regla vive en un solo sitio del dominio
  (`EntryCounts.of`), que #31 cambiará para contar por tipo sin tocar el contrato.
- Migración Flyway: columna `class_session_id` opcional en `entry`, con clave ajena a `class_session` e índice para
  listar las entradas de una clase por fecha.
- El alta de una entrada toma el mismo bloqueo por propietario que empezar una clase, para que ninguna entrada quede
  asignada a una clase que se está finalizando a la vez.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`): la entrada registrada con una clase en curso queda asociada a ella y la
  respuesta lleva `classSessionId`.
- `class-sessions` (de `15-iniciar-sesion-clase`): consultar las entradas de una clase con sus contadores de errores y
  mejoras.

Las dos capacidades llegan con changes aún sin archivar (#28 y #15); este change solo añade requisitos (`ADDED`), sin
modificar los suyos.

## Impact

- **API**: `apis/openapi/lessoner/` gana el path `/class-sessions/{id}/entries` (tag `class-sessions`, operación
  `listClassSessionEntries` en `ClassSessionsApi`), el esquema `ClassSessionEntries` y el campo `classSessionId` en
  `Entry`. `POST /api/entries` no cambia su petición.
- **Módulos**: `domain` (`Entry.register` recibe la clase en curso, `EntryCounts`), `application` (el alta de entradas
  y una consulta nueva, `readmodels/ClassSessionEntries` y métodos nuevos en `EntryRepository`),
  `infrastructure/lessoner-postgresql` (columna, mapper, consulta y migración), `api-rest` (`ClassSessionsController`
  y mappers) y `boot` (tests de integración).
- **Base de datos**: `entry.class_session_id` con clave ajena e índice. Las entradas que ya existan quedan sin clase.
- **Dependencias entre PRs**: necesita el agregado `ClassSession`, `ClassSessionRepository` (con `lockOwner` y
  `findActive`) y la tabla `class_session` de [#15](https://github.com/reinalx/mic-lessoner/issues/15), y el agregado
  `Entry`, su alta y la tabla `entry` de [#28](https://github.com/reinalx/mic-lessoner/issues/28). Se apila sobre la
  rama que tenga las dos (o sale de `main` si ya están mergeadas).
- **SPA**: [reinalx/spa-lessoner#6](https://github.com/reinalx/spa-lessoner/issues/6) consume este contrato tal cual.
  Al resincronizar, los mocks tipados de `Entry` de reinalx/spa-lessoner#9 tienen que añadir `classSessionId`.

## Fuera de alcance

- Elegir la clase de una entrada sin clase en curso, cambiarla o quitarla, y la marca «apuntada después»:
  [#75](https://github.com/reinalx/mic-lessoner/issues/75) ([#77](https://github.com/reinalx/mic-lessoner/issues/77)).
  Aquí la petición de alta no admite indicar la clase.
- Finalizar una clase y su resumen (duración, pendientes, etiquetas más repetidas):
  [#19](https://github.com/reinalx/mic-lessoner/issues/19) ([#21](https://github.com/reinalx/mic-lessoner/issues/21)).
- Listado y detalle de clases pasadas: [#22](https://github.com/reinalx/mic-lessoner/issues/22)
  ([#24](https://github.com/reinalx/mic-lessoner/issues/24)), que podrá reutilizar esta consulta.
- El tipo de entrada (error o mejora): [#29](https://github.com/reinalx/mic-lessoner/issues/29) /
  [#31](https://github.com/reinalx/mic-lessoner/issues/31). Aquí solo se deja el recuento listo para él.
- Paginar las entradas de una clase: una clase tiene decenas de entradas como mucho (ver design.md).
- Contadores dentro de `ClassSession`: el contrato de #15 no cambia.
