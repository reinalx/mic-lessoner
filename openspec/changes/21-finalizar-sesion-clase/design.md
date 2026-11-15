## Context

- `main` tiene `11-acceso-sesion` (`CurrentOwner`, `Clock`, CSRF, `FunctionalException` con `details`, el
  `GlobalExceptionHandler` de Problem Details). El resto de piezas llega con changes aprobados y sin implementar, que se
  reutilizan sin redefinir sus contratos:
  - `15-iniciar-sesion-clase` ([#15](https://github.com/reinalx/mic-lessoner/issues/15#issuecomment-6164722848)):
    agregado `ClassSession` con `isActive` y `finish(now)` (hoy `check(isActive)`, «lo reutilizará #21»),
    `ClassSessionRepository` (`lockOwner`, `findActive`, `findById(ownerId, id)`, `save`), el esquema `ClassSession`,
    el tag `class-sessions` y `ClassSessionsController`. `StartClassSessionHandler` ya finaliza la clase en curso con
    `finishActive`.
  - `18-entradas-clase-activa` ([#18](https://github.com/reinalx/mic-lessoner/issues/18#issuecomment-6168453449)):
    `EntryCounts.of(entries)` (hoy todo es error), `EntryRepository.findByClassSession(ownerId, id)`, el alta que toma
    `lockOwner` y lee el reloj después, y `GET /api/class-sessions/{id}/entries`. Su design dejó anotado para #21:
    «finalizar tiene que tomar la hora después del bloqueo».
  - `47-catalogo-etiquetas` ([#47](https://github.com/reinalx/mic-lessoner/issues/47#issuecomment-6168816321)):
    `Entry.tagIds` e `isPending = explanation == null || tagIds.isEmpty()`, `Tag`, `TagUsage`,
    `TagRanking.byUsage` (uso descendente, después nombre con `Collator` `es` de fuerza primaria, después `id`),
    `TagRepository.findAllByIds(ownerId, ids)` y el esquema `Tag { id, name, color }`.
- Diseño y decisiones: [#20](https://github.com/reinalx/mic-lessoner/issues/20) (`<!-- design: 20 -->`), con las de
  [#14](https://github.com/reinalx/mic-lessoner/issues/14) y [#17](https://github.com/reinalx/mic-lessoner/issues/17).
  En `H19-Resumen-*`, las etiquetas más repetidas son 3, con su número, y el empate entre dos etiquetas con 1 entrada
  sale por orden alfabético.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato que consume reinalx/spa-lessoner#7.
- Una sola regla de dominio para finalizar, compartida con «Finalizarla y empezar otra».
- Que el resumen salga de las reglas que ya existen (contadores, pendiente, orden de etiquetas), sin repetirlas.

**Non-Goals:**
- Listado de clases ni contadores en `ClassSession` (#24).
- Cambios de esquema, índices o consultas nuevas en PostgreSQL.

## Decisions

### 1. Contrato de API

En `v1/services/class-sessions/`: `class-sessions-finish.yml` y `class-sessions-summary.yml`; esquemas en
`v1/components/class-sessions/components.yml`. Tag `class-sessions`; `{id}` `format: uuid`.

| Operación | `operationId` | Respuestas |
|---|---|---|
| `POST /api/class-sessions/{id}/finish` | `finishClassSession` | `200` `ClassSession` · `400` (`VALIDATION_ERROR`, `id` no es UUID) · `401` · `403` (`ACCESS_DENIED`, CSRF) · `404` (`RESOURCE_NOT_FOUND`) · `409` `Problem` (`CLASS_SESSION_ALREADY_FINISHED`) · `500` |
| `GET /api/class-sessions/{id}/summary` | `getClassSessionSummary` | `200` `ClassSessionSummary` · `400` · `401` · `404` (`RESOURCE_NOT_FOUND`) · `500` |

```yaml
ClassSessionSummary:
  type: object
  required: [session, durationMinutes, entryCount, errorCount, improvementCount, pendingCount, topTags]
  properties:
    session: { $ref: '#/components/schemas/ClassSession' }
    durationMinutes:
      type: integer
      format: int32
      minimum: 0
      nullable: true
      description: Minutes between the clock minutes of startedAt and endedAt (18:00 to 19:05 is 65). Null while in progress.
    entryCount: { type: integer, format: int32, minimum: 0 }
    errorCount:
      type: integer
      format: int32
      minimum: 0
      description: Same count as listClassSessionEntries. Until entries have a type, every entry counts as a mistake.
    improvementCount: { type: integer, format: int32, minimum: 0 }
    pendingCount:
      type: integer
      format: int32
      minimum: 0
      description: Entries of the class whose `pending` is true
    topTags:
      type: array
      maxItems: 3
      description: >
        Most repeated tags in the entries of the class, by number of entries, then by name (Spanish alphabetical
        order, ignoring case and accents). Only tags used in the class.
      items: { $ref: '#/components/schemas/TagCount' }
TagCount:
  type: object
  required: [tag, count]
  properties:
    tag: { $ref: '../tags/components.yml#/components/schemas/Tag' }
    count: { type: integer, format: int32, minimum: 1 }
```

- `finish` es un `POST` de acción sobre la clase, sin cuerpo, con `security: [sessionCookie, csrfHeader]`.
  Alternativa descartada: `PATCH /api/class-sessions/{id}` con `endedAt`. Dejaría al cliente elegir la hora, y el
  diseño pide que sea siempre la del momento de finalizar; además ese `PATCH` ya tiene otra semántica en #15.
- Responde `200` con la clase finalizada: la SPA no necesita otra lectura para pintar el aviso «Clase finalizada a las
  HH:MM».
- `409 CLASS_SESSION_ALREADY_FINISHED` (nuevo `ErrorCode`) sin `details`: la SPA trata ese caso como «ya está
  finalizada» y abre el resumen, que pide aparte. Así también un reintento tras perder la respuesta acaba bien.
- `durationMinutes` lo calcula el servidor para que el resumen y el listado de #24 den la misma cifra. Se cuenta entre
  minutos de reloj (`startedAt` y `endedAt` truncados al minuto) para que coincida con la franja «18:00–19:05 · 1 h 05
  min» que pinta la SPA. Alternativa descartada: minutos completos transcurridos, que darían `64` en el escenario de
  18:00:40 a 19:05:10.
- `entryCount` va explícito aunque hoy sea `errorCount + improvementCount`: la SPA decide «Clase sin errores» por él y
  no depende de cómo cuente los tipos #31.

### 2. Quién calcula el resumen: el servidor

`pendingCount` y `topTags` (y el resto) los calcula el servidor, no la SPA a partir de las entradas:

- Las reglas ya viven en el dominio: `pending` en `Entry.isPending` y el orden de etiquetas (uso, después nombre con el
  `Collator` de `es`, después `id`) en `TagRanking` de #47. En la SPA habría que repetir el desempate alfabético en
  español.
- La pantalla necesita la clase por `id` al recargar o al llegar desde el listado de #22, y #15 no tiene
  `GET /api/class-sessions/{id}` (el alcance de #24 lo incluye). El resumen trae `session` y deja la pantalla montada
  con dos lecturas (resumen y entradas de #18) sin adelantar ese endpoint.
- #24 (contadores por clase en el listado) y las métricas («errores por clase», clases sin errores) reutilizarán
  `ClassSessionSummary`.

Coste: la pantalla hace dos peticiones ligeras, y tras completar una pendiente la SPA vuelve a pedir el resumen (su
consulta depende de las entradas, mecanismo de reinalx/spa-lessoner#11). Alternativa descartada: calcular todo en la
SPA desde `GET …/entries`. Ahorra el endpoint, pero repite el orden de etiquetas y aun así necesita leer la clase por
`id`.

### 3. Dominio

- `ClassSession.finish(now)` (de #15): si la clase ya tiene hora de fin, lanza
  `FunctionalException(CLASS_SESSION_ALREADY_FINISHED)` en lugar de `check(isActive)`. Es la regla de dominio que
  comparten `StartClassSessionHandler` (con `finishActive` solo llega una clase en curso, así que su comportamiento no
  cambia) y el comando nuevo.
- `ClassSession.durationMinutes(): Int?`: `null` si está en curso; si no, `ChronoUnit.MINUTES.between` de las dos horas
  truncadas al minuto.
- `ErrorCode.CLASS_SESSION_ALREADY_FINISHED(409, "The class session is already finished")`.
- `domain/classsession/ClassSessionSummary(session, durationMinutes, counts: EntryCounts, entryCount, pendingCount,
  topTags: List<TagUsage>)` con la factoría `ClassSessionSummary.of(session, entries, tags)`:
  - `counts = EntryCounts.of(entries)` (#18) y `pendingCount = entries.count { it.isPending }` (#47);
  - `topTags`: cuenta cada `tagId` en las entradas, monta un `TagUsage` por etiqueta usada (con su `Tag` de `tags`) y
    toma los 3 primeros de `TagRanking.byUsage`. Así el orden es el mismo que el de `GET /api/tags`, pero con el uso
    dentro de la clase.
  - `require` que `tags` contenga todas las etiquetas referidas: el caso de uso las carga filtrando por propietario.

### 4. Casos de uso (`application`)

**Comando** `ports/input/commands/finishclasssession`: `FinishClassSessionCommand(id)`, `FinishClassSessionUseCase` y
`FinishClassSessionHandler` (`@Transactional`, `CurrentOwner`, `Clock`):

1. `ownerId = currentOwner.get()` y `classSessionRepository.lockOwner(ownerId)`.
2. `session = findById(ownerId, id)` o `FunctionalException(RESOURCE_NOT_FOUND)`.
3. `now = clock.instant()`, **después** del bloqueo, como el alta de #18.
4. `save(session.finish(now))` y devuelve la clase finalizada.

Con el mismo bloqueo que el alta de entradas, una entrada que se registra a la vez queda o bien en la clase con
`occurredAt` anterior a su fin, o bien sin clase. Dos finalizaciones a la vez se serializan y la segunda lee la clase ya
finalizada (`409`). Alternativa descartada: `SELECT … FOR UPDATE` de la fila de la clase; no ordena el reloj respecto al
alta de entradas, que bloquea por propietario.

**Consulta** `ports/input/queries/getclasssessionsummary`: `GetClassSessionSummaryQuery(id)`,
`GetClassSessionSummaryUseCase` y `GetClassSessionSummaryHandler` (`@Transactional(readOnly = true)`):

1. `findById(ownerId, id)` o `RESOURCE_NOT_FOUND`.
2. `entries = entryRepository.findByClassSession(ownerId, id)` (#18).
3. `tags = tagRepository.findAllByIds(ownerId, unión de los tagIds)` (#47), una sola consulta; si no hay ninguno, no
   consulta.
4. Devuelve `ClassSessionSummary.of(session, entries, tags)`.

Sin consultas agregadas en SQL: una clase tiene decenas de entradas y ya se leen enteras para la lista (#18).

### 5. API REST (`api-rest`)

`ClassSessionsController` gana `finishClassSession(id)` (`200` con `ClassSessionDTO`) y `getClassSessionSummary(id)`
(`200` con `ClassSessionSummaryDTO`). `ClassSessionRestMapper` mapea el resumen reutilizando el mapeo de `ClassSession`
y el de `Tag` (`TagRestMapper` de #47). El `400` de un `id` no UUID lo da el `handleTypeMismatch` que ya amplía #18 a
variables de ruta.

## Risks / Trade-offs

- [Tres PRs de base sin mergear (#15, #18, #47)] → La rama de #21 se apila sobre la que tenga las tres (o sale de
  `main` si ya están). Si al implementarlo `TagUsage` o `TagRanking` tienen otra forma, `ClassSessionSummary.of` se
  adapta a ella sin cambiar el contrato.
- [`StartClassSessionHandler` debe leer la hora tras `lockOwner`] → #18 lo comprueba (su tarea 3.4); aquí se cubre el
  comando nuevo con `verifyOrder`.
- [`finish` cambia de `check` a error funcional] → Solo lo llama `StartClassSessionHandler` con una clase en curso; sus
  tests siguen igual y se añade el caso de clase ya finalizada en el dominio.
- [Resumen y entradas son dos lecturas] → Pueden reflejar momentos distintos durante un refresco. Las dos se vuelven a
  pedir juntas al cambiar una entrada, y una clase finalizada no recibe entradas nuevas.
- [`409` sin `details`] → Si la SPA necesitara la hora real de fin, la tiene en el resumen.
- [`durationMinutes` en minutos de reloj] → Una clase de 18:00:59 a 18:01:00 dura `1`. Es lo que se ve en la franja.

## Migration Plan

Sin migraciones. Marcha atrás: revertir el despliegue; las clases finalizadas con este endpoint son filas normales de
`class_session`.
