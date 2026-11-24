## Context

- Este change va encima de dos changes aún sin implementar:
  - `54-ver-entradas-tabla` (reinalx/mic-lessoner#54): `GET /api/entries` (`listEntries`, `page`/`size`, `EntryPage`),
    `ListEntriesQuery`/`Handler`, `EntryRepository.findPage` y, en `EntryPostgresqlAdapter`, el predicado único
    `listedBy` que comparten el recuento, los ids paginados y la carga con etiquetas; índice
    `ix_entry_owner_occurred_at (owner_id, occurred_at DESC, created_at DESC, id DESC)`.
  - `40-pendientes-completar` (reinalx/mic-lessoner#40): `EntryFilters(pending: Boolean?)` en
    `application/ports/output/entry`, `ListEntriesQuery(filters, page, size) : SearchQuery<EntryFilters>`,
    `listedBy(ownerId, filters)` con `pendingOnly()` y `EntryRepository.count(ownerId, filters)`.
- `31-registrar-mejora` (reinalx/mic-lessoner#31) añade `EntryType` (`ERROR`/`IMPROVEMENT`) al dominio, a la columna
  `entry.type` (`VARCHAR(20)`, sin índice: «lo decidirá #57») y al contrato como esquema `EntryType`.
- `entry.class_session_id` es nullable (#77) con el índice parcial
  `ix_entry_class_session_occurred_at (class_session_id, occurred_at DESC, created_at DESC) WHERE class_session_id IS NOT NULL`.
- `entry_tag (entry_id, tag_id)` con clave primaria e índice `ix_entry_tag_tag (tag_id)`; en JPA es el
  `@ElementCollection` `EntryDb.tagIds`.
- El borrado lógico de #43 (`deleted_at` + `@SQLRestriction` en `EntryDb`) se aplica solo a toda consulta sobre
  `EntryDb`, también a esta.
- `ClassSessionsController.regionZone` (#24) ya valida una zona IANA de región y lanza
  `InvalidRequestParameterException("timeZone")` → `400 VALIDATION_ERROR` con el campo en `errors`. El dominio tiene
  un precedente de rango de fechas en una zona: `MonthRange` (#24).
- Diseño aprobado: [#56](https://github.com/reinalx/mic-lessoner/issues/56). La SPA muestra «N entradas» y, en el
  panel móvil, «Ver N entradas», que se actualiza mientras se eligen filtros.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende reinalx/spa-lessoner#18, como parámetros opcionales de la misma
  operación: la SPA de #17 y #13 sigue funcionando sin cambios.
- Una condición por filtro en el único predicado del listado, de forma que el recuento, la página y la futura búsqueda
  de #60 la compartan.
- Sin consultas por entrada ni duplicados por la unión con etiquetas.

**Non-Goals:**
- Lo que proposal.md deja fuera de alcance.
- Índices nuevos (§5).

## Decisions

### 1. Contrato

Parámetros nuevos del `get` de `v1/services/entries/entries.yml` (los de #54 y #40 no cambian):

| Parámetro | Esquema | Significado |
|---|---|---|
| `occurredFrom` | `string`, `format: date` | Desde ese día incluido, en `timeZone` |
| `occurredTo` | `string`, `format: date` | Hasta ese día incluido, en `timeZone` |
| `timeZone` | `string`, `maxLength: 64` | Zona IANA del dispositivo; obligatoria si llega alguna fecha |
| `type` | `$ref EntryType` | Solo ese tipo |
| `tagId` | `array` de `string` `uuid`, `maxItems: 50`, `style: form`, `explode: true` | Al menos una de esas etiquetas |
| `classSession` | `string`, `pattern: '^(none\|<uuid>)$'` | Esa clase, o `none` para las entradas sin clase |

```yaml
    - name: occurredFrom
      in: query
      description: >
        Only entries that happened on this day or later, in timeZone. Requires timeZone. Together with occurredTo it
        cannot be later than it.
      schema: { type: string, format: date }
    - name: occurredTo
      in: query
      description: Only entries that happened on this day or earlier, in timeZone. Requires timeZone.
      schema: { type: string, format: date }
    - name: timeZone
      in: query
      description: IANA region time zone of the client, used to read occurredFrom and occurredTo. Ignored without them.
      schema: { type: string, maxLength: 64 }
    - name: type
      in: query
      description: Only entries of this type.
      schema: { $ref: '../../components/entries/components.yml#/components/schemas/EntryType' }
    - name: tagId
      in: query
      description: Only entries that have at least one of these tags. Unknown tags match nothing.
      style: form
      explode: true
      schema:
        type: array
        maxItems: 50
        items: { type: string, format: uuid }
    - name: classSession
      in: query
      description: >
        Only entries of this class session, or none for the entries without a class session. Unknown class sessions
        match nothing.
      schema:
        type: string
        pattern: '^(none|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})$'
```

La descripción de `listEntries` y la de `EntryPage.totalElements` dicen que todos los filtros se combinan (Y) y que
`totalElements` cuenta las que los cumplen todos.

- **Fechas del día más zona, no instantes.** La regla acordada es por días («hasta no puede ser anterior a desde»,
  ambos incluidos) y la SPA agrupa y muestra por días en la zona del dispositivo; con `LocalDate` + `timeZone` la
  validación es una comparación de fechas y el servidor resuelve el cambio de hora. Es el mismo patrón que `timeZone`
  en `GET /api/class-sessions` (#24). Alternativa descartada: `occurredFrom`/`occurredBefore` como `date-time`, que
  obliga a la SPA a calcular medianoches y deja la regla «desde ≤ hasta» en términos de instantes.
- **Una clase en un solo parámetro** (`classSession` = id o `none`). Alternativa descartada: `classSessionId` +
  `withoutClassSession=true`, que admite combinaciones contradictorias que habría que rechazar.
- **Etiquetas inexistentes o de otro propietario no dan error**: el filtro siempre va con el propietario, así que no
  filtra nada ajeno, y la SPA quita del filtro las etiquetas que ya no existen (historia #55). Lo mismo con las clases.
- `maxItems: 50` limita la URL; el catálogo inicial tiene muchas menos.
- Sin parámetros nuevos de orden: el orden sigue fijo (#54).

### 2. Errores

- `occurredFrom`/`occurredTo`/`tagId` mal formados y `type` desconocido → conversión de Spring →
  `MethodArgumentTypeMismatchException` → `handleTypeMismatch` (ya existe) → `400 VALIDATION_ERROR`.
- `maxItems`, `maxLength` y `pattern` → validación generada (`@Size`, `@Pattern`) → `handleConstraintViolation` /
  `handleHandlerMethodValidationException` (ya existen).
- Reglas entre parámetros, en `EntriesController` con `InvalidRequestParameterException` (ya existe):
  - alguna fecha y `timeZone` ausente o no válida → campo `timeZone`. Se extrae `regionZone` de
    `ClassSessionsController` a una función compartida de `api-rest` para no duplicarla.
  - `occurredTo` anterior a `occurredFrom` → campo `occurredTo`.

### 3. Casos de uso (`application`) y dominio

- `domain/entry/OccurrencePeriod`: value object con `start` (incluido) y `end` (excluido) como `Instant`, cada uno
  opcional, y la factoría `OccurrencePeriod.of(from: LocalDate?, to: LocalDate?, zone: ZoneId)`:
  `start = from.atStartOfDay(zone)`, `end = to.plusDays(1).atStartOfDay(zone)`. Invariantes con `require`: al menos
  una fecha y `to` no anterior a `from` (el controlador ya las ha comprobado, así que son defensas). Como `MonthRange`,
  sin Spring y con tests unitarios (cambio de hora incluido).
- `application/ports/output/entry/`:
  - `ClassSessionFilter`: `sealed interface` con `Of(classSessionId: ClassSessionId)` y `None`.
  - `EntryFilters` (de #40) gana `period: OccurrencePeriod? = null`, `type: EntryType? = null`,
    `tagIds: Set<TagId> = emptySet()` y `classSession: ClassSessionFilter? = null`. #60 añadirá el texto aquí.
- `ListEntriesHandler`, `findPage` y `count` no cambian de firma: reciben `EntryFilters`.

### 4. Persistencia (`infrastructure/lessoner-postgresql`)

`listedBy` pasa a componer una condición por filtro presente:

```kotlin
private fun listedBy(ownerId: OwnerId, filters: EntryFilters): Predicate =
    ExpressionUtils.allOf(
        ENTRY.ownerId.eq(ownerId.value),
        pendingCondition(filters.pending),
        filters.period?.let(::occurredIn),
        filters.type?.let { ENTRY.type.eq(it) },
        filters.tagIds.takeIf { it.isNotEmpty() }?.let(::taggedWithAny),
        filters.classSession?.let(::inClassSession),
    )
```

- `occurredIn`: `occurredAt.goe(start)` y `occurredAt.lt(end)`, cada uno si existe.
- `taggedWithAny`: `ENTRY.tagIds.any().in(ids)`, que Hibernate traduce a `exists (select 1 from entry_tag where
  entry_id = e.id and tag_id in (...))`. Es una subconsulta, no un `join`: no duplica filas, así que el recuento y el
  `offset/limit` siguen siendo exactos. Si la traducción no fuese esa (se comprueba en el IT con el SQL registrado), se
  usa `JPAExpressions` con la subconsulta explícita, como prevé #40 para `pendingOnly`.
- `inClassSession`: `classSessionId.eq(id)` o `classSessionId.isNull`.
- `ExpressionUtils.allOf` ignora los `null`, así que sin filtros queda el predicado de #54.
- El recuento, los ids paginados y la carga con etiquetas de #54 usan este predicado sin más cambios.

**Recuento para «Ver N entradas»**: la SPA pide `listEntries` con los filtros elegidos, `page=0&size=1`, y lee
`totalElements`. Alternativa descartada: `GET /api/entries/count` con los mismos filtros (una sola sentencia frente a
cuatro). Se descarta por ahora porque duplica la lista de parámetros en el contrato, la vista previa solo se pide
mientras el panel móvil está abierto y la página de una entrada es barata con los índices de §5. Si hiciera falta, se
añade sin tocar este contrato.

### 5. Índices: ninguno nuevo

Con un único propietario y cientos o pocos miles de entradas:
- Periodo: `ix_entry_owner_occurred_at` (#54) cubre `owner_id = ? AND occurred_at >= ? AND occurred_at < ?` y el orden.
- Clase: `ix_entry_class_session_occurred_at` (#77) cubre una clase; `none` se resuelve con el índice del propietario.
- Etiquetas: la subconsulta usa la clave primaria `(entry_id, tag_id)` de `entry_tag`.
- Tipo: dos valores, poca selectividad; un índice no compensa su mantenimiento.

Se revisará con `EXPLAIN` si el volumen crece. Así se cumple el «Índices necesarios» de la issue: se justifica que no
hace falta ninguno.

### 6. API REST (`api-rest`)

- `EntriesController.listEntries(page, size, pending, occurredFrom, occurredTo, timeZone, type, tagId, classSession)`
  valida las reglas de §2 y construye `EntryFilters` con un método de `EntryRestMapper` (`toFilters`), que traduce
  `EntryTypeDTO` → `EntryType`, los `UUID` a `TagId` y `classSession` (`none` → `ClassSessionFilter.None`; un uuid →
  `ClassSessionFilter.Of`).
- La respuesta (`EntryPageDTO`) no cambia.

### 7. PRs

Una PR apilada sobre la rama de reinalx/mic-lessoner#40: contrato (primer commit tras el change), dominio y casos de
uso, persistencia, API e IT. Necesita `entry.type` de reinalx/mic-lessoner#31: si #31 no está en `main` al empezar,
el filtro por tipo se implementa en último lugar y la pila se rebasa con `--onto` cuando #31 entre.

## Risks / Trade-offs

- [#54, #40 y #31 sin aprobar ni implementar] → la PR se apila y se rebasa; mientras, la `[FE]` trabaja con MSW desde
  el contrato de este change.
- [La zona del dispositivo cambia entre peticiones (viaje)] → el periodo se lee en la zona que manda la SPA en cada
  petición, la misma con la que agrupa por días; no hay estado en el servidor.
- [`tagIds.any().in(...)` traducido como `join`] → el IT comprueba con una entrada que tiene dos de las etiquetas
  pedidas que sale una sola vez y que `totalElements` la cuenta una vez; si no, subconsulta explícita.
- [Vista previa del panel con `size=1`] → cuatro sentencias cortas por cambio en el panel; asumible con un usuario.

## Migration Plan

Sin cambios de esquema ni de datos. Rollback: retirar los parámetros (la SPA de reinalx/spa-lessoner#18 depende de
ellos; la de #17 y #13 no).
