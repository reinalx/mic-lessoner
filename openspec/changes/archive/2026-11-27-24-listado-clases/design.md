## Context

- `main` tiene `11-acceso-sesion` (`CurrentOwner`, `Clock`, `GlobalExceptionHandler` con Problem Details y
  `handleConstraintViolation`) y, de la plantilla, `application/utils/searchs` (`SearchQuery`, `SearchResult`,
  `Sorter`) y `QueryDslConfig` (`JPAQueryFactory`). Aún no hay ningún listado paginado: este es el primero.
- El resto llega con changes aprobados y sin implementar, que se reutilizan sin redefinir sus contratos:
  - `15-iniciar-sesion-clase` ([#15](https://github.com/reinalx/mic-lessoner/issues/15#issuecomment-6164722848)):
    `ClassSession`, `ClassSessionRepository` (`findById`, `findActive`…), tabla `class_session`, el esquema
    `ClassSession`, el fichero `v1/services/class-sessions/class-sessions.yml` (con `post`; su design dice «#24 añadirá
    `get`»), `ClassSessionsController` y `PATCH /api/class-sessions/{id}`, que pasó de #24 a #15. Su design deja «el
    índice para listar por fecha llegará con #24».
  - `18-entradas-clase-activa` ([#18](https://github.com/reinalx/mic-lessoner/issues/18#issuecomment-6168453449)):
    `entry.class_session_id` con el índice `ix_entry_class_session_occurred_at`, `EntryCounts.of(entries)` (hoy todo es
    error), `EntryRepository.findByClassSession` y el `handleTypeMismatch` ampliado a variables de ruta.
  - `47-catalogo-etiquetas` ([#47](https://github.com/reinalx/mic-lessoner/issues/47#issuecomment-6168816321)):
    `Entry.tagIds` (`EntryDb.tagIds` como `@ElementCollection` perezosa sobre `entry_tag`) e
    `isPending = explanation == null || tagIds.isEmpty()`.
  - `21-finalizar-sesion-clase` ([#21](https://github.com/reinalx/mic-lessoner/issues/21#issuecomment-6169091880)):
    `ClassSession.durationMinutes()`, `ClassSessionSummary.of(session, entries, tags)` y
    `GET /api/class-sessions/{id}/summary`, cuyo design anticipa que #24 reutilizará `ClassSessionSummary`.
- Diseño: [#23](https://github.com/reinalx/mic-lessoner/issues/23) (`<!-- design: 23 -->`), mesas `H22-*`.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato del listado, del que depende reinalx/spa-lessoner#8, con lo justo para las tarjetas y
  la tabla, y servible también al selector de clases de #77.
- Que los contadores del listado sean siempre los mismos que los del resumen de #21, porque salen de las mismas reglas
  de dominio.
- Un número fijo de consultas por página, sin consultas por clase.

**Non-Goals:**
- Listar la clase en curso, filtrar o buscar.
- Agregados SQL de entradas que dupliquen las reglas de `EntryCounts` o `isPending`.

## Decisions

### 1. Contrato de API

`get` en `v1/services/class-sessions/class-sessions.yml` (el `post` es de #15), tag `class-sessions`; esquemas en
`v1/components/class-sessions/components.yml`.

| Operación | `operationId` | Parámetros | Respuestas |
|---|---|---|---|
| `GET /api/class-sessions` | `listClassSessions` | `timeZone` (query, obligatorio) · `page` (query, `int32`, `minimum: 0`, `default: 0`) · `size` (query, `int32`, `1..50`, `default: 20`) | `200` `ClassSessionPage` · `400` (`VALIDATION_ERROR`) · `401` · `500` |

```yaml
ClassSessionPage:
  type: object
  required: [items, months, page, size, totalElements, totalPages]
  properties:
    items:
      type: array
      description: Finished class sessions, most recent first (startedAt, then id). The one in progress is never listed.
      items: { $ref: '#/components/schemas/ClassSessionOverview' }
    months:
      type: array
      description: >
        One element per month with some class in items, most recent first. classCount is the owner's total of
        finished classes starting in that month, in the requested time zone, whether or not they are in this page.
      items: { $ref: '#/components/schemas/ClassSessionMonth' }
    page: { type: integer, format: int32, minimum: 0 }
    size: { type: integer, format: int32, minimum: 1, maximum: 50 }
    totalElements: { type: integer, format: int64, minimum: 0 }
    totalPages: { type: integer, format: int32, minimum: 0 }
ClassSessionOverview:
  type: object
  description: Same values as ClassSessionSummary of the class, without topTags
  required: [session, durationMinutes, entryCount, errorCount, improvementCount, pendingCount]
  properties:
    session: { $ref: '#/components/schemas/ClassSession' }
    durationMinutes: { type: integer, format: int32, minimum: 0 }
    entryCount: { type: integer, format: int32, minimum: 0 }
    errorCount: { type: integer, format: int32, minimum: 0 }
    improvementCount: { type: integer, format: int32, minimum: 0 }
    pendingCount: { type: integer, format: int32, minimum: 0 }
ClassSessionMonth:
  type: object
  required: [month, classCount]
  properties:
    month: { type: string, pattern: '^\d{4}-(0[1-9]|1[0-2])$', example: '2026-10' }
    classCount: { type: integer, format: int32, minimum: 1 }
```

```yaml
# parámetro timeZone
name: timeZone
in: query
required: true
schema: { type: string, maxLength: 64, example: Europe/Madrid }
description: IANA region time zone of the client. Months are computed with it.
```

- **Elementos con la forma del resumen, sin `topTags`.** `ClassSessionOverview` repite los nombres y el significado
  de `ClassSessionSummary` (#21) para que la SPA los pinte igual. Alternativas descartadas:
  - devolver `ClassSessionSummary` por clase: obliga a calcular etiquetas más repetidas que el listado no muestra
    (el diseño las deja para el detalle);
  - componer `ClassSessionSummary` con `allOf` de `ClassSessionOverview`: cambiaría la forma generada del contrato de
    #21, aprobado y que ya consume reinalx/spa-lessoner#7.
  - `durationMinutes` no es `nullable` aquí: solo se listan clases finalizadas.
- **Solo finalizadas, sin filtro de estado.** El diseño nunca lista la clase en curso (la pinta la banda de #14) y el
  selector de #77 solo se abre sin clase en curso. Un parámetro `status` no lo pide nadie.
- **Paginación por número de página (`page`/`size`)**, con `SearchResult` de la plantilla (`items`, `totalElements`,
  `totalPages`, `page`, `size`), que es lo que el contrato expone. Alternativa descartada: cursor (keyset) con
  `before`. Es más robusto si cambian las clases entre dos páginas, pero aquí solo cambian al finalizar una clase, y
  la SPA invalida entonces el listado entero (lo vuelve a pedir desde la página 0). Para el caso residual (finalizar
  en otro dispositivo mientras se desplaza), la SPA descarta duplicados por `id`.
- **`months` con el total de cada mes.** La cabecera «Octubre 2026 · 4 clases» necesita el total del mes aunque sus
  clases lleguen en dos páginas; la SPA no puede saberlo con lo cargado. Alternativas descartadas:
  - que la SPA cuente lo cargado: la cabecera cambiaría de «3 clases» a «4 clases» al cargar la página siguiente;
  - paginar por meses: un mes puede tener muchas clases y el tamaño de página dejaría de estar acotado.
- **`timeZone` obligatorio.** El mes de una clase depende de la zona (una clase del 31 de octubre a las 23:30 UTC es
  de noviembre en Madrid), y la SPA agrupa con la zona del dispositivo. Obligatorio para que ningún cliente agrupe
  en UTC sin darse cuenta. Solo zonas de región (`ZoneRegion`): un desfase fijo (`+02:00`, `Z`) se rechaza, porque no
  sigue los cambios de horario.

### 2. Sin `GET /api/class-sessions/{id}`

El alcance de la issue lo nombraba, pero ningún criterio de #22 lo necesita: el detalle de una clase pasada es la
pantalla `/clases/:id` de reinalx/spa-lessoner#7, que ya se monta con el resumen (trae `session`) y las entradas, y se
refresca con ellos. Añadirlo sería una tercera lectura de lo mismo. Coste asumido: la cabecera `Location` del `201`
de #15 apunta a un recurso sin `GET` (#15 ya lo dejó anotado como riesgo). Si #77 necesitara leer una clase suelta (la
clase de una entrada fuera de las páginas cargadas), lo añadiría allí con `findById`, que ya existe.

### 3. Dominio

- `ClassSession.startMonth(zone: ZoneId): YearMonth`: mes de `startedAt` en esa zona.
- `ClassEntryStats(counts: EntryCounts, entryCount, pendingCount)` en `domain/classsession`, con
  `ClassEntryStats.of(entries)`: `counts = EntryCounts.of(entries)` (#18), `entryCount = entries.size` y
  `pendingCount = entries.count { it.isPending }` (#47). Se extrae de `ClassSessionSummary.of` (#21), que pasa a usarla
  sin cambiar su contrato ni sus tests: así el listado y el resumen no pueden dar cifras distintas.
- `ClassSessionOverview(session, durationMinutes, stats: ClassEntryStats)`, con `ClassSessionOverview.of(session,
  entries)`: `require(!session.isActive)`, `require` que todas las entradas sean de esa clase,
  `durationMinutes = session.durationMinutes()!!` (#21) y `stats = ClassEntryStats.of(entries)`.
- `MonthRange.of(month: YearMonth, zone: ZoneId)`: el intervalo `[inicio, fin)` de ese mes en esa zona, en `Instant`.

### 4. Casos de uso (`application`)

**Consulta** `ports/input/queries/listclasssessions`: `ListClassSessionsQuery(page, size, zone)`,
`ListClassSessionsUseCase` y `ListClassSessionsHandler` (`@Transactional(readOnly = true)`, `CurrentOwner`):

1. `result = classSessionRepository.findFinished(ownerId, page, size): SearchResult<ClassSession>`.
2. `entries = entryRepository.findByClassSessions(ownerId, ids de la página)`, una sola lectura (si la página está
   vacía, no consulta), agrupadas por `classSessionId`.
3. `items = result.items.map { ClassSessionOverview.of(it, entradas de esa clase) }`, en el orden de la página.
4. Para cada mes distinto de `startMonth(zone)` en la página (como mucho `size`, normalmente uno o dos):
   `classSessionRepository.countFinishedStartedBetween(ownerId, MonthRange.of(mes, zone))`.
5. Devuelve `readmodels/ClassSessionList(page: SearchResult<ClassSessionOverview>, months: List<ClassSessionMonthCount>)`.

Son, por página, la consulta de la página, su recuento, una lectura de entradas y una por mes visible: un número fijo
que no crece con las clases de la página.

Alternativa descartada para los contadores: agregarlos en SQL (`COUNT(*) FILTER (WHERE explanation IS NULL OR NOT
EXISTS (…entry_tag…))` agrupado por clase). Es una sola consulta, pero copia en SQL la regla de `isPending` y la de
`EntryCounts`, que #31 cambiará al añadir el tipo; el listado y el resumen podrían divergir. Leer las entradas de 20
clases (unas cientos de filas) es asumible para un solo usuario, y es el mismo criterio que siguió #21.

Alternativa descartada para los meses: calcularlos en PostgreSQL con `AT TIME ZONE :zone` y `GROUP BY`. Funciona, pero
depende de que los nombres de zona de Java y de PostgreSQL coincidan y PostgreSQL interpreta al revés el signo de los
desfases POSIX. Calcular los intervalos en Kotlin y contar por rango de `started_at` usa el índice nuevo y no tiene ese
problema.

Puertos nuevos:
- `ClassSessionRepository.findFinished(ownerId, page, size): SearchResult<ClassSession>` y
  `countFinishedStartedBetween(ownerId, from: Instant, to: Instant): Long`.
- `EntryRepository.findByClassSessions(ownerId, ids: Collection<ClassSessionId>): List<Entry>`, que filtra por
  propietario aunque las clases ya lo estén.

### 5. Persistencia (`infrastructure/lessoner-postgresql`)

`V<AAAAMMDDHHmm>__add_finished_class_session_index.sql`, con marca posterior a las de #15, #18 y #47:

```sql
CREATE INDEX ix_class_session_owner_finished_started_at
    ON class_session (owner_id, started_at DESC, id DESC)
    WHERE ended_at IS NOT NULL;
```

- `findFinished` con QueryDSL (`JPAQueryFactory`): `owner_id = ? AND ended_at IS NOT NULL ORDER BY started_at DESC, id
  DESC OFFSET ? LIMIT ?`, más su `count`. Lo cubre el índice parcial.
- `countFinishedStartedBetween`: el mismo filtro con `started_at >= ? AND started_at < ?`.
- `findByClassSessions` con QueryDSL y `leftJoin(entryDb.tagIds).fetchJoin()` y `distinct`: trae las entradas de la
  página con sus etiquetas en una consulta, en vez de cargar `entry_tag` entrada a entrada por ser perezosa. Usa
  `ix_entry_class_session_occurred_at` de #18.

### 6. API REST (`api-rest`)

- `ClassSessionsController.listClassSessions(timeZone, page, size)`: convierte `timeZone` a `ZoneId` y llama a la
  consulta; `ClassSessionRestMapper` mapea `ClassSessionList` a `ClassSessionPageDTO` (reutiliza el mapeo de
  `ClassSession`; `YearMonth` → `"AAAA-MM"`).
- `page` y `size` los valida Bean Validation con los límites de la spec (`@Min`, `@Max` generados), que llegan a
  `handleHandlerMethodValidationException`/`handleConstraintViolation` como `400 VALIDATION_ERROR` con el campo. Un
  valor que no es número lo cubre el `handleTypeMismatch` de #18 (que se amplía a parámetros de consulta si hace
  falta).
- `timeZone` no se puede validar con la spec: `ZoneId.of` falla con `DateTimeException`, o devuelve un `ZoneOffset`.
  En los dos casos el controlador lanza `InvalidRequestParameterException(field = "timeZone")`, una excepción de
  `api-rest` que `GlobalExceptionHandler` publica como `400 VALIDATION_ERROR` con ese campo en `errors`. No va al
  dominio: es un error de formato de la petición, no una regla de negocio.

## Risks / Trade-offs

- [Cuatro PRs de base sin mergear (#15, #18, #47 y #21)] → Se apila sobre la rama de #21, que ya va encima de las
  otras. La migración lleva marca posterior a las suyas.
- [Paginación por número de página] → Si se finaliza una clase en otro dispositivo mientras se desplaza la lista, una
  clase podría repetirse en la página siguiente. La SPA descarta duplicados por `id`; finalizar en este dispositivo
  invalida el listado entero.
- [Leer las entradas de la página para contar] → Unas cientos de filas por página. Si molestara, se pasaría a un
  agregado SQL con un test que compare listado y resumen.
- [`ClassSessionSummary.of` cambia por dentro] → Sus tests de #21 siguen igual; el IT compara listado y resumen.
- [`timeZone` obligatorio] → Un cliente que no lo envíe recibe `400`. La SPA y #77 lo envían siempre; la descripción
  del parámetro lo explica.
- [Sin `GET /api/class-sessions/{id}`] → Ver §2.

## Migration Plan

1. Flyway crea el índice al arrancar. No hay datos que mover.
2. Marcha atrás: revertir el despliegue. El índice no molesta a la versión anterior.
