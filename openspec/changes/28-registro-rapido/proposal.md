## Why

La historia [reinalx/mic-lessoner#26](https://github.com/reinalx/mic-lessoner/issues/26) pide apuntar en segundos lo
que se dijo mal y cómo se dice bien, sin perder lo escrito si falla el guardado y sin duplicar la entrada al
reintentar. Esta subtarea, [reinalx/mic-lessoner#28](https://github.com/reinalx/mic-lessoner/issues/28), crea en el
backend la entrada y su alta: es la base sobre la que crecen el resto de historias de la épica
[#25](https://github.com/reinalx/mic-lessoner/issues/25) y las de sesiones de clase
([#12](https://github.com/reinalx/mic-lessoner/issues/12)), así que el modelo y el contrato tienen que poder ampliarse
sin romper la API.

## What Changes

- Contrato OpenAPI del recurso `entries` (API-first, primer commit tras el change; desbloquea la `[FE]`
  [reinalx/spa-lessoner#9](https://github.com/reinalx/spa-lessoner/issues/9)):
  - `POST /api/entries` con la cabecera obligatoria `Idempotency-Key` (UUID que genera el cliente) y el cuerpo
    `RegisterEntryRequest { originalText, correctedText, explanation? }`.
  - `201` con la entrada creada. Si llega otra vez la misma clave con el mismo contenido, `200` con la entrada que ya
    se creó, sin crear otra. Con la misma clave y otro contenido, `409 IDEMPOTENCY_KEY_REUSED`.
  - `400 VALIDATION_ERROR` que dice qué campos faltan o no valen, `401` sin sesión y `403` sin token CSRF, como el
    resto de la API.
  - La respuesta `Entry` lleva `id`, las dos frases, `explanation` (o `null`), `pending` y las fechas `occurredAt`,
    `createdAt` y `updatedAt`.
- Agregado `Entry` en el dominio: propietario, frase original, forma correcta, explicación opcional, fecha del suceso,
  creación y modificación. La fecha del suceso la pone el servidor al registrarla; el cliente no la envía.
- Regla de dominio «pendiente de completar»: de momento, una entrada sin explicación. Se ampliará con las etiquetas en
  [#45](https://github.com/reinalx/mic-lessoner/issues/45) sin cambiar el contrato.
- Caso de uso `RegisterEntry` (CQRS), con la entrada siempre a nombre del propietario autenticado (`CurrentOwner`).
- Migración Flyway de la tabla `entry`, con la clave de idempotencia única por propietario.
- `GlobalExceptionHandler` responde `400 VALIDATION_ERROR` también cuando falta una cabecera obligatoria o no tiene el
  formato esperado.

## Capabilities

### New Capabilities
- `entries`: registro de entradas (errores) con sus campos obligatorios y opcionales, fecha automática, estado
  «pendiente de completar», idempotencia de los reintentos y pertenencia al propietario autenticado.

### Modified Capabilities
<!-- No hay specs previas en openspec/specs/. La capacidad `auth` llega con el change 11-acceso-sesion, aún sin
     archivar; aquí solo se usa (sesión, CSRF y CurrentOwner), sin cambiar sus requisitos. -->

## Impact

- **API**: `apis/openapi/lessoner/` gana el tag `entries` (genera `EntriesApi`), el path `/entries`, los esquemas
  `RegisterEntryRequest` y `Entry` y el parámetro `IdempotencyKey`.
- **Módulos**: `domain` (`entry`: `Entry`, `EntryId`, `EntryText`, `Explanation`; `idempotency`: `IdempotencyKey` y
  `RequestFingerprint`; nuevo `ErrorCode`), `application` (`commands/registerentry` y `ports/output/entry`),
  `infrastructure/lessoner-postgresql` (`EntryDb`, mapper, repositorio, adaptador y migración), `api-rest`
  (`EntriesController`, su mapper y `GlobalExceptionHandler`) y `boot` (tests de integración).
- **Base de datos**: tabla `entry` en el esquema `lessoner`.
- **Dependencias entre PRs**: necesita el `CurrentOwner`, el `OwnerId`, la sesión y el CSRF de la `[BE]`
  [#11](https://github.com/reinalx/mic-lessoner/issues/11) (PR #97, sin mergear), así que su PR va apilada sobre
  `feat/11-acceso-sesion`.
- **SPA**: la `[FE]` [reinalx/spa-lessoner#9](https://github.com/reinalx/spa-lessoner/issues/9) consume este contrato
  tal cual.

## Fuera de alcance

- Tipo de entrada (error o mejora): llega con [#29](https://github.com/reinalx/mic-lessoner/issues/29)
  ([#31](https://github.com/reinalx/mic-lessoner/issues/31)). Hasta entonces, toda entrada es un error.
- Etiquetas y la ampliación de «pendiente» a «sin etiquetas»: [#45](https://github.com/reinalx/mic-lessoner/issues/45).
- Asociar la entrada a la sesión activa o a otra sesión: [#16](https://github.com/reinalx/mic-lessoner/issues/16) y
  [#75](https://github.com/reinalx/mic-lessoner/issues/75).
- Elegir la fecha de la entrada: [#32](https://github.com/reinalx/mic-lessoner/issues/32) (ver los riesgos de
  design.md).
- Consultar, listar, contar pendientes, editar o eliminar entradas: [#35](https://github.com/reinalx/mic-lessoner/issues/35),
  [#38](https://github.com/reinalx/mic-lessoner/issues/38) y [#41](https://github.com/reinalx/mic-lessoner/issues/41).
  Por eso la respuesta `201` no lleva `Location`: aún no hay `GET /api/entries/{id}`.
- Caducar o purgar las claves de idempotencia.
