## Why

La historia [reinalx/mic-lessoner#22](https://github.com/reinalx/mic-lessoner/issues/22) pide consultar las clases
anteriores, de la más reciente a la más antigua, con su fecha, su duración y su número de errores y mejoras, y abrir
cada una con sus entradas. Hoy el backend solo sabe leer la clase en curso (#15) y una clase concreta por partes:
su resumen (#21) y sus entradas (#18). Esta subtarea, [reinalx/mic-lessoner#24](https://github.com/reinalx/mic-lessoner/issues/24),
publica el listado que consume la `[FE]` [reinalx/spa-lessoner#8](https://github.com/reinalx/spa-lessoner/issues/8).

Sigue el diseño aprobado en [reinalx/mic-lessoner#23](https://github.com/reinalx/mic-lessoner/issues/23) (mesas
`H22-*`, comentario `<!-- design: 23 -->`): en la pestaña «Clases» solo salen las clases finalizadas (la clase en curso
ocupa la banda de arriba), agrupadas por mes con su número de clases («Octubre 2026 · 4 clases») y cargadas por
páginas al desplazarse. Cada clase muestra fecha, hora de inicio, duración, errores, mejoras y pendientes; las
etiquetas no salen en el listado.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `class-sessions`:
  - `GET /api/class-sessions` (`listClassSessions`): página de las clases **finalizadas** del propietario, de la más
    reciente a la más antigua, con `page` (desde 0), `size` (1 a 50, 20 por defecto) y `timeZone` (zona IANA del
    dispositivo, obligatoria). Responde `200` con `ClassSessionPage`:
    - `items`: cada clase como `ClassSessionOverview` (`session`, `durationMinutes`, `entryCount`, `errorCount`,
      `improvementCount`, `pendingCount`), con los mismos nombres y la misma regla que `ClassSessionSummary` de #21,
      sin `topTags`;
    - `months`: cuántas clases finalizadas tiene en total cada mes que aparece en la página, en la zona pedida, para
      que la cabecera de un mes sea correcta aunque sus clases lleguen en dos páginas;
    - `page`, `size`, `totalElements` y `totalPages`.
  - `400 VALIDATION_ERROR` si `page`, `size` o `timeZone` no son válidos; `401` sin sesión.
- Los contadores salen de las reglas del dominio que ya existen (`EntryCounts.of` de #18, `Entry.isPending` de #47 y
  `ClassSession.durationMinutes` de #21), calculados para toda la página con una sola lectura de entradas: nunca una
  petición ni una consulta por clase.
- Migración Flyway con el índice para listar las clases finalizadas de un propietario por fecha, que #15 dejó para
  esta subtarea.
- **El `PATCH /api/class-sessions/{id}` (título y nota) no se propone aquí**, aunque figure en el alcance de la
  issue: lo movió a `15-iniciar-sesion-clase` ([#15](https://github.com/reinalx/mic-lessoner/issues/15#issuecomment-6164722848)),
  porque editar el título y la nota ya entra en la historia #13. El detalle de una clase pasada lo usa tal cual.
- **Tampoco `GET /api/class-sessions/{id}`**: el detalle de una clase pasada es la pantalla de #19, que se monta con
  `GET /api/class-sessions/{id}/summary` (#21, ya trae `session`) y `GET /api/class-sessions/{id}/entries` (#18). Ver
  design.md §2.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `class-sessions` (de `15-iniciar-sesion-clase`, `18-entradas-clase-activa` y `21-finalizar-sesion-clase`): listar
  las clases finalizadas con sus contadores, por páginas y con el total de clases de cada mes. La capacidad llega con
  changes aún sin archivar; este change solo añade requisitos (`ADDED`).

## Impact

- **API**: `apis/openapi/lessoner/v1/services/class-sessions/class-sessions.yml` gana `get` (`listClassSessions` en
  `ClassSessionsApi`); `v1/components/class-sessions/components.yml` gana `ClassSessionPage`, `ClassSessionOverview`
  y `ClassSessionMonth`. Reutiliza `ClassSession` (#15) sin cambiarlo.
- **Módulos**: `domain` (`ClassSessionOverview`, mes de una clase en una zona), `application` (consulta
  `ListClassSessions`, read model y métodos nuevos en `ClassSessionRepository` y `EntryRepository`; reutiliza
  `SearchResult`), `infrastructure/lessoner-postgresql` (QueryDSL, migración del índice), `api-rest`
  (`ClassSessionsController.listClassSessions` y el `400` de `timeZone`) y `boot` (test de integración).
- **Base de datos**: índice parcial nuevo en `class_session`; sin cambios de tablas.
- **Dependencias entre PRs**: necesita `ClassSession`, `ClassSessionRepository` y el tag `class-sessions` de
  [#15](https://github.com/reinalx/mic-lessoner/issues/15), `EntryCounts` y `entry.class_session_id` de
  [#18](https://github.com/reinalx/mic-lessoner/issues/18), `Entry.tagIds` e `isPending` de
  [#47](https://github.com/reinalx/mic-lessoner/issues/47) y `ClassSession.durationMinutes` de
  [#21](https://github.com/reinalx/mic-lessoner/issues/21), todos aprobados y sin implementar. Se apila sobre la rama
  de #21.
- **SPA**: [reinalx/spa-lessoner#8](https://github.com/reinalx/spa-lessoner/issues/8) consume este contrato tal cual.
- **Backlog**: el selector «¿De qué clase es?» de [#75](https://github.com/reinalx/mic-lessoner/issues/75)
  ([#77](https://github.com/reinalx/mic-lessoner/issues/77), reinalx/spa-lessoner#24) puede usar este mismo endpoint:
  solo se abre sin clase en curso (así que «finalizadas» son todas), necesita las recientes agrupadas por mes con su
  fecha y su franja (`session.startedAt` y `endedAt`) y «Ver clases anteriores» es pedir la página siguiente. Los
  contadores le sobran, pero no le estorban.

## Fuera de alcance

- `PATCH /api/class-sessions/{id}`: ya es de #15 (ver arriba).
- `GET /api/class-sessions/{id}`: no lo necesita esta historia (design.md §2). Si #77 lo necesitara para pintar la
  clase de una entrada que no está en las páginas cargadas, se añade allí.
- Resumen de una clase y etiquetas más repetidas: #21. Entradas de una clase: #18.
- Filtros o búsqueda de clases, y listar la clase en curso: el diseño no los pide.
- El tipo de entrada (error o mejora): [#31](https://github.com/reinalx/mic-lessoner/issues/31). Hasta entonces toda
  entrada cuenta como error, como en #18 y #21.
- Métricas («errores por clase»): otra épica.
