## Why

La historia [reinalx/mic-lessoner#19](https://github.com/reinalx/mic-lessoner/issues/19) pide finalizar la clase en
curso al acabarla, con la hora de fin guardada sola, y ver un resumen: duración, errores y mejoras, entradas pendientes
de completar y etiquetas más repetidas. Una clase sin entradas es válida y cuenta como una clase sin errores. Hoy el
backend solo finaliza una clase como parte de «Finalizarla y empezar otra» (`finishActive` de #15) y no sabe resumirla.
Esta subtarea, [reinalx/mic-lessoner#21](https://github.com/reinalx/mic-lessoner/issues/21), publica las dos
operaciones que consume la `[FE]` [reinalx/spa-lessoner#7](https://github.com/reinalx/spa-lessoner/issues/7).

Sigue el diseño aprobado en [reinalx/mic-lessoner#20](https://github.com/reinalx/mic-lessoner/issues/20) (mesas
`H19-*`, comentario `<!-- design: 20 -->`): la hora de fin es siempre la del momento de finalizar, también en una
clase que se quedó abierta; el resumen es el detalle de la clase y lo reutilizará el detalle de una clase pasada de
[#22](https://github.com/reinalx/mic-lessoner/issues/22).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `class-sessions`:
  - `POST /api/class-sessions/{id}/finish` (`finishClassSession`): finaliza una clase en curso del propietario con la
    hora del servidor y responde `200` con la `ClassSession` de #15, ya con `endedAt`. Sin cuerpo; exige CSRF.
    `409` con el `code` nuevo `CLASS_SESSION_ALREADY_FINISHED` si ya estaba finalizada, y `404 RESOURCE_NOT_FOUND`
    si no existe o es de otro propietario.
  - `GET /api/class-sessions/{id}/summary` (`getClassSessionSummary`): `200` con `ClassSessionSummary`: la clase,
    `durationMinutes`, `entryCount`, `errorCount`, `improvementCount`, `pendingCount` y `topTags` (las 3 etiquetas
    más repetidas en la clase, cada una con su número). Vale para cualquier clase del propietario.
- Las reglas viven en el dominio y reutilizan las que ya existen: `ClassSession.finish` de #15 (que pasa a lanzar un
  error funcional si la clase ya terminó), `EntryCounts.of` de #18, `Entry.isPending` y el orden de `TagRanking` de
  #47.
- Finalizar toma el bloqueo por propietario de #15 (`lockOwner`) y lee la hora después, en el mismo orden que el alta
  de entradas de #18: ninguna entrada queda en una clase que terminó antes de su `occurredAt`.
- Sin migraciones: no cambia el esquema.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `class-sessions` (de `15-iniciar-sesion-clase` y `18-entradas-clase-activa`): finalizar una clase y consultar su
  resumen. La capacidad llega con changes aún sin archivar; este change solo añade requisitos (`ADDED`).

## Impact

- **API**: `apis/openapi/lessoner/` gana los paths `/class-sessions/{id}/finish` y `/class-sessions/{id}/summary`
  (dos operaciones nuevas en `ClassSessionsApi`) y los esquemas `ClassSessionSummary` y `TagCount`. Reutiliza
  `ClassSession` (#15) y `Tag` (#47) sin cambiarlos.
- **Módulos**: `domain` (`ClassSession.finish` y `durationMinutes`, `ClassSessionSummary`, `ErrorCode`),
  `application` (un comando y una consulta), `api-rest` (`ClassSessionsController` y su mapper) y `boot` (tests de
  integración). `infrastructure/lessoner-postgresql` no cambia: usa `findById`, `lockOwner`, `findByClassSession` y
  `findAllByIds`, que ya existen.
- **Dependencias entre PRs**: necesita `ClassSession`, `ClassSessionRepository` y el tag `class-sessions` de
  [#15](https://github.com/reinalx/mic-lessoner/issues/15), `EntryCounts` y `EntryRepository.findByClassSession` de
  [#18](https://github.com/reinalx/mic-lessoner/issues/18) y `Tag`, `TagRanking`, `TagRepository` y `Entry.tagIds` de
  [#47](https://github.com/reinalx/mic-lessoner/issues/47), todos aprobados y sin implementar. Se apila sobre la rama
  que tenga los tres.
- **SPA**: [reinalx/spa-lessoner#7](https://github.com/reinalx/spa-lessoner/issues/7) consume este contrato tal cual.
- **Backlog**: [#24](https://github.com/reinalx/mic-lessoner/issues/24) puede montar el detalle de una clase pasada
  sobre `GET /api/class-sessions/{id}/summary` sin un `GET /api/class-sessions/{id}` propio.

## Fuera de alcance

- «Finalizarla y empezar otra»: ya es `finishActive` de #15. Este change solo hace que comparta la regla de dominio.
- Listado de clases pasadas, con su duración y sus contadores: [#24](https://github.com/reinalx/mic-lessoner/issues/24).
- Completar las entradas pendientes: usa `PATCH /api/entries/{id}` de #37 y #47; aquí no hay nada nuevo.
- El tipo de entrada (error o mejora): [#31](https://github.com/reinalx/mic-lessoner/issues/31). Hasta entonces toda
  entrada cuenta como error, como en #18.
- Métricas («errores por clase»): una clase finalizada sin entradas queda guardada y cuenta con `0`; calcularlas es
  de otra épica.
- Reabrir una clase finalizada o cambiar sus horas.
