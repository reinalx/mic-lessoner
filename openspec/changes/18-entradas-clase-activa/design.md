## Context

- Parte de dos changes aprobados y aún sin mergear, de los que reutiliza contratos y código sin redefinirlos:
  - `15-iniciar-sesion-clase` ([#15](https://github.com/reinalx/mic-lessoner/issues/15)): agregado `ClassSession`
    (`isActive`, `ownerId`…), puerto `ClassSessionRepository` con `lockOwner(ownerId)` (bloqueo consultivo de
    transacción por propietario), `findActive(ownerId)` y `findById(ownerId, id)`, tabla `class_session`, el tag
    `class-sessions` (`ClassSessionsApi`, `ClassSessionsController`) y el esquema `ClassSession`.
  - `28-registro-rapido` ([#28](https://github.com/reinalx/mic-lessoner/issues/28)): agregado `Entry` con la factoría
    `Entry.register(…, now)`, `RegisterEntryHandler` con idempotencia (`insertIfAbsent` + `findByIdempotencyKey`),
    `EntryRepository`, tabla `entry`, el esquema `Entry` en `v1/components/entries/components.yml`, `EntryRestMapper`
    y el `handleTypeMismatch` de `GlobalExceptionHandler`. Su design.md §6 ya preveía para #16 «`classSessionId`
    opcional; el alta asigna la sesión activa; `classSessionId` en `Entry`; nada nuevo en la petición».
- `11-acceso-sesion` ya está en `main`: `CurrentOwner`, `Clock`, sesión y CSRF.
- Decisiones de comportamiento: [#17](https://github.com/reinalx/mic-lessoner/issues/17) (`<!-- design: 17 -->`) y
  [#76](https://github.com/reinalx/mic-lessoner/issues/76) (`<!-- design: 76 -->`).

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato (`/class-sessions/{id}/entries` y `Entry.classSessionId`), del que depende
  reinalx/spa-lessoner#6, con una forma que reutilicen #19 (resumen) y #22 (detalle de una clase pasada).
- Que la regla «con clase en curso, la entrada va a ella» viva en el dominio y no dependa del cliente.
- Que los contadores pasen a contar mejoras en cuanto exista el tipo, cambiando una sola función.

**Non-Goals:**
- Paginación, filtros o búsquedas sobre las entradas de una clase (y por tanto QueryDSL).
- Contadores en `ClassSession`, en el resumen o en el listado de clases: son de #21 y #24.

## Decisions

### 1. La asociación la hace el servidor al registrar la entrada

`RegisterEntryHandler` busca la clase en curso del propietario y `Entry.register` la asigna. La petición
`RegisterEntryRequest` no cambia.

Por qué en el servidor y no en el cliente:
- La regla aprobada en #76 es «con clase en curso, siempre a ella, sin elección». Si la enviara el cliente, el servidor
  tendría que validarla igual (que sea la clase en curso y del propietario), así que el campo no aportaría nada y
  abriría la puerta a incoherencias.
- La SPA puede tener en caché una clase que ya se finalizó o se empezó en otro dispositivo. El servidor decide con el
  estado real, y la respuesta (`classSessionId`) le dice a la SPA dónde quedó.
- Funciona igual desde cualquier pantalla, cualquier cliente y en los reintentos con borrador de #9.

Alternativa descartada: `classSessionId` en la petición (lo que hará #77 para elegir una clase sin clase en curso).
Cuando llegue, será opcional y su ausencia mantendrá este comportamiento (regla de crecimiento de `28-registro-rapido`
§6). Con clase en curso, #77 tendrá que rechazar o ignorar una clase distinta, según la regla de #76.

### 2. Contrato de API

**`Entry`** (`v1/components/entries/components.yml`) gana un campo requerido y anulable, como `explanation`, para que
la forma sea estable:

```yaml
classSessionId:
  type: string
  format: uuid
  nullable: true
  description: >
    Class session the entry belongs to, or null. On registration the server sets it to the class in progress, if any;
    the request cannot choose it.
```

**`GET /api/class-sessions/{id}/entries`**, en `v1/services/class-sessions/class-sessions-entries.yml`, tag
`class-sessions`:

| Operación | `operationId` | Respuestas |
|---|---|---|
| `GET /api/class-sessions/{id}/entries` | `listClassSessionEntries` | `200` `ClassSessionEntries` · `400` (`VALIDATION_ERROR`, `id` no es UUID) · `401` · `404` (`RESOURCE_NOT_FOUND`) · `500` |

```yaml
ClassSessionEntries:
  type: object
  required: [errorCount, improvementCount, entries]
  properties:
    errorCount:
      type: integer
      format: int32
      minimum: 0
      description: Entries that are mistakes. Until entries have a type, every entry counts as a mistake.
    improvementCount:
      type: integer
      format: int32
      minimum: 0
      description: Entries that are improvements. Always 0 until entries have a type.
    entries:
      type: array
      description: Every entry of the class, most recent first (occurredAt, then createdAt)
      items:
        $ref: '../entries/components.yml#/components/schemas/Entry'
```

- `{id}` es `format: uuid`, como en el `PATCH` de #15. Solo `GET`: sin CSRF.
- Va en el tag `class-sessions` porque el recurso es la clase: `ClassSessionsApi` gana `listClassSessionEntries` y lo
  implementa el `ClassSessionsController` de #15.
- Sin paginación: una clase dura una o dos horas y tiene decenas de entradas. Alternativa descartada: reutilizar
  `SearchQuery`/`SearchResult` con página, que obligaría a la SPA a juntar páginas para poner la entrada nueva arriba y
  a sumar contadores de páginas que no ha cargado. Si hiciera falta paginar, se añadirían parámetros opcionales sin
  romper el contrato.
- Contadores en esta respuesta y no en `ClassSession`. Alternativa descartada: añadir `errorCount` e
  `improvementCount` a `ClassSession`. Cambiaría las respuestas de #15, incluida la `details.activeSession` del `409`,
  que el dominio arma sin conocer las entradas. La SPA saca los contadores del indicador de esta misma consulta.

### 3. Dominio

- `Entry` gana `classSessionId: ClassSessionId?`.
- `Entry.register(ownerId, originalText, correctedText, explanation, activeSession: ClassSession?, now)`: la entrada
  toma `activeSession?.id`. `require` que `activeSession`, si viene, esté en curso y sea del mismo propietario: el caso
  de uso siempre la lee filtrando por él, así que un fallo es un error de programación.
- `registrationFingerprint()` no incluye la clase: no la elige el cliente. Un reintento devuelve la entrada original con
  su clase, aunque la clase haya terminado entretanto.
- `EntryCounts(errors: Int, improvements: Int)` en `domain/entry`, con `EntryCounts.of(entries: List<Entry>)`. Hoy
  cuenta todas como errores. Es el único sitio que cambiará #31 al añadir el tipo
  (`entries.count { it.type == IMPROVEMENT }`).

### 4. Casos de uso (`application`)

**Alta de una entrada** (`RegisterEntryHandler`, de #28), en su transacción:

1. `ownerId = currentOwner.get()`.
2. `classSessionRepository.lockOwner(ownerId)` y `active = classSessionRepository.findActive(ownerId)`.
3. `now = clock.instant()`, **después** del bloqueo, y `Entry.register(…, active, now)`.
4. El resto sigue como en #28 (`insertIfAbsent`, reintento, `409`).

El bloqueo es el mismo con el que #15 serializa empezar una clase (y «Finalizarla y empezar otra»). Así, una clase no
se finaliza entre que se lee como en curso y se guarda la entrada, y la entrada toma su fecha ya dentro de la clase: no
puede quedar asociada a una clase con hora de fin anterior a su `occurredAt`, que #75 mostraría como «apuntada
después». Alternativa descartada: no bloquear. Con un solo usuario el choque es casi imposible, pero cuesta una línea
evitarlo y el bloqueo dura lo que la transacción. Otra alternativa: `SELECT … FOR SHARE` sobre la fila de la clase en
curso. Bloquea menos, pero no ordena el reloj de la entrada respecto al de la clase nueva de «Finalizarla y empezar
otra».

**Consulta nueva** `ports/input/queries/listclasssessionentries`: `ListClassSessionEntriesQuery(classSessionId)`,
`ListClassSessionEntriesUseCase` y `ListClassSessionEntriesHandler` (`@Transactional(readOnly = true)`):

1. `classSessionRepository.findById(ownerId, id)` o `FunctionalException(RESOURCE_NOT_FOUND)`.
2. `entries = entryRepository.findByClassSession(ownerId, id)`, ya ordenadas.
3. Devuelve `readmodels/ClassSessionEntries(entries, EntryCounts.of(entries))`.

`EntryRepository` gana `findByClassSession(ownerId, classSessionId): List<Entry>`. Filtra por propietario aunque la
clase ya lo esté, como toda lectura.

### 5. Persistencia (`infrastructure/lessoner-postgresql`)

`V<AAAAMMDDHHmm>__add_class_session_to_entry.sql`, con marca posterior a las de #15 y #28:

```sql
ALTER TABLE entry
    ADD COLUMN class_session_id UUID
        CONSTRAINT fk_entry_class_session REFERENCES class_session (id);

CREATE INDEX ix_entry_class_session_occurred_at
    ON entry (class_session_id, occurred_at DESC, created_at DESC)
    WHERE class_session_id IS NOT NULL;
```

- Las entradas que ya existan quedan con `class_session_id` `NULL`. No hay `ON DELETE`: ninguna historia borra clases.
- `EntryDb.classSessionId: UUID?`, `EntryMapper` y `ValueObjectMapper` (ya mapea `ClassSessionId` desde #15).
  La inserción nativa de `insertIfAbsent` añade la columna.
- `EntryJpaRepository.findByOwnerIdAndClassSessionIdOrderByOccurredAtDescCreatedAtDesc`: consulta derivada. QueryDSL
  queda para las búsquedas con filtros dinámicos (tabla de registros, pendientes), no para una lista fija.

### 6. API REST (`api-rest`)

- `ClassSessionsController.listClassSessionEntries(id)` llama a la consulta y responde `200` con
  `ClassSessionEntriesDTO`. `ClassSessionRestMapper` mapea los contadores y reutiliza `EntryRestMapper` para cada
  entrada, que ahora incluye `classSessionId`.
- Un `{id}` que no es UUID: el `handleTypeMismatch` que añade #28 para las cabeceras tiene que cubrir también las
  variables de ruta (`field` = `id`). Si ya lo hace, solo se prueba.

## Risks / Trade-offs

- [Depende de dos PRs sin mergear] #15 y #28 salen cada una de `main`. → La rama de #18 se apila sobre una que tenga
  las dos (por ejemplo, #28 apilada sobre #15 y #18 encima); si ya están mergeadas, sale de `main`. La migración lleva
  marca posterior a las dos.
- [Empezar y finalizar tienen que tomar la hora después del bloqueo] Si `StartClassSessionHandler` (#15, con
  `finishActive`) o el finalizar de #21 tomaran la hora antes de `lockOwner`, una entrada que obtuvo el bloqueo antes
  podría quedar con fecha posterior al fin de su clase. → El design de #15 no fija ese orden: se comprueba al
  implementar esta subtarea y, si hace falta, se mueve la lectura del reloj detrás del bloqueo en esta misma PR, con
  su test. Queda anotado para #21.
- [Altas serializadas por propietario] Dos altas simultáneas del mismo propietario se esperan unos milisegundos. → Con
  un solo usuario no se nota; en multiusuario el bloqueo es por propietario.
- [Respuesta sin paginar] Una clase con cientos de entradas devolvería todas. → No es realista en una clase; se
  paginaría con parámetros opcionales.
- [`improvementCount` siempre `0` hasta #31] → Es el valor correcto mientras toda entrada es un error; #31 cambia
  `EntryCounts.of` y la SPA no tiene que cambiar.
- [Los mocks tipados de la SPA] `Entry.classSessionId` es requerido: al resincronizar el contrato, los mocks de
  reinalx/spa-lessoner#9 fallan el typecheck hasta añadirlo. → Lo hace reinalx/spa-lessoner#6.

## Migration Plan

1. Flyway añade la columna y el índice al arrancar. Las entradas anteriores quedan sin clase; no hay datos que mover.
2. Marcha atrás: revertir el despliegue. La columna anulable no molesta a la versión anterior, que no la lee.
