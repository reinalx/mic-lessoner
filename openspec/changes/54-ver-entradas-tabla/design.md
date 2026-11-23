## Context

- `main` ya tiene todo lo que este change reutiliza: `Entry` con `tagIds` e `isPending` (#47), `entry.class_session_id`
  (#18), `TaggedEntries` (etiquetas de varias entradas con una sola lectura, ordenadas por nombre), el esquema `Entry` y
  `EntryRestMapper.toDto(TaggedEntry)`, `SearchResult` (#24), `QueryDslConfig` y `GlobalExceptionHandler` con
  `handleConstraintViolation` y `handleTypeMismatch` (los `400` de `page` y `size` de #24).
- `EntryDb.tagIds` es un `@ElementCollection(fetch = EAGER)` sobre `entry_tag`. Con `selectFrom(ENTRY)` sin
  `fetchJoin`, Hibernate lanza una consulta de etiquetas por entrada; con `fetchJoin` y `offset/limit` pagina en
  memoria (HHH90003004). Ninguna de las dos vale para un listado paginado.
- Índices de `entry`: solo `ix_entry_class_session_occurred_at` (parcial, por clase). No hay ninguno por propietario.
- El único listado paginado es `GET /api/class-sessions` (#24): `page`/`size` con `@Min`/`@Max` en la spec,
  `SearchResult` y `offset/limit` con QueryDSL. Este change sigue ese patrón.
- Diseño: [#53](https://github.com/reinalx/mic-lessoner/issues/53) (`<!-- design: 53 -->`), mesas `H52-*`. La SPA
  agrupa por días y formatea fechas con la zona del dispositivo; solo necesita `occurredAt`.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende reinalx/spa-lessoner#17, con la misma `Entry` que ya usa la SPA.
- Un número fijo de consultas por página (recuento, ids, entradas con etiquetas y etiquetas), sin consultas por
  entrada.
- Dejar un único punto, el predicado del listado, donde #57 y #60 añadan sus condiciones.

**Non-Goals:**
- Filtros, búsqueda, recuento de pendientes, detalle o borrado (ver proposal.md, Fuera de alcance).
- Paginación por cursor (ver §2).

## Decisions

### 1. Contrato de API

`get` en `v1/services/entries/entries.yml` (el `post` es de #28), tag `entries`; `EntryPage` en
`v1/components/entries/components.yml` y registrado en `openapi-rest.yml`.

| Operación | `operationId` | Parámetros | Respuestas |
|---|---|---|---|
| `GET /api/entries` | `listEntries` | `page` (query, `int32`, `minimum: 0`, `default: 0`) · `size` (query, `int32`, `1..50`, `default: 20`) | `200` `EntryPage` · `400` (`VALIDATION_ERROR`) · `401` · `500` |

```yaml
get:
  tags: [entries]
  operationId: listEntries
  summary: List the entries
  description: >
    Every entry of the authenticated owner, from any class session or none, most recent first (occurredAt, then
    createdAt, then id, all descending). The order is fixed.
  parameters:
    - name: page
      in: query
      description: Page number, starting at 0
      schema: { type: integer, format: int32, minimum: 0, default: 0 }
    - name: size
      in: query
      description: Entries per page
      schema: { type: integer, format: int32, minimum: 1, maximum: 50, default: 20 }
  responses:
    '200':
      description: A page of entries
      content:
        application/json:
          schema: { $ref: '../../components/entries/components.yml#/components/schemas/EntryPage' }
    '400': { $ref: '../../components/errors/components.yml#/components/responses/BadRequest' }
    '401': { $ref: '../../components/errors/components.yml#/components/responses/Unauthorized' }
    '500': { $ref: '../../components/errors/components.yml#/components/responses/InternalServerError' }
```

```yaml
EntryPage:
  type: object
  required: [items, page, size, totalElements, totalPages]
  properties:
    items:
      type: array
      description: Entries of the page, most recent first (occurredAt, then createdAt, then id, all descending)
      items: { $ref: '#/components/schemas/Entry' }
    page: { type: integer, format: int32, minimum: 0 }
    size: { type: integer, format: int32, minimum: 1, maximum: 50 }
    totalElements:
      type: integer
      format: int64
      minimum: 0
      description: Entries of the owner that match the request
    totalPages: { type: integer, format: int32, minimum: 0 }
```

- `EntryPage` copia la forma de `ClassSessionPage` (#24) sin `months`: la SPA ya sabe leerla (`nextPageNumber`).
- Sin `timeZone`: a diferencia de #24, el servidor no agrupa; la SPA agrupa por días con `occurredAt`.
- Los filtros de #57 y la búsqueda de #60 serán parámetros de consulta opcionales de esta misma operación.

### 2. Paginación por número de página, no por cursor

Se usa `page`/`size` con `offset/limit`, como #24. Alternativa: cursor (`occurredAt`, `createdAt`, `id`) con
*keyset*. Se descarta porque:
- #55 pide «cuántos resultados hay» con los filtros, y `totalElements` lo da ya con la misma consulta de recuento.
- Es el patrón que ya usa la SPA (`useInfiniteQuery` + `nextPageNumber`) y el backend (`SearchResult`).
- El desplazamiento de `offset` cuando se registra o borra una entrada mientras se pagina no llega al usuario: la SPA
  invalida el listado al registrar, editar o borrar, y `useInfiniteQuery` vuelve a pedir todas las páginas cargadas
  desde la primera; además descarta `id` repetidos al unir páginas.
- Con un único propietario y cientos o pocos miles de entradas, el coste de `offset` es despreciable con el índice de
  §5.

### 3. Caso de uso (`application`)

- `ports/input/queries/listentries/`: `ListEntriesQuery(page: Int, size: Int)`, `ListEntriesUseCase` y
  `ListEntriesHandler`, `@Transactional(readOnly = true)`:
  1. `ownerId = currentOwner.get()`;
  2. `page = entryRepository.findPage(ownerId, query.page, query.size)` → `SearchResult<Entry>`;
  3. devuelve `SearchResult<TaggedEntry>` con `taggedEntries.of(ownerId, page.items)` y los mismos `totalElements`,
     `totalPages`, `page` y `size`.
- `EntryRepository.findPage(ownerId, page, size): SearchResult<Entry>`.
- No hace falta read model nuevo: `SearchResult<TaggedEntry>` es la respuesta.
- `TaggedEntries.of` con una lista vacía no consulta etiquetas (ya lo hace `tagsOf`). Si una etiqueta de una entrada
  no existiera lanzaría `TAG_NOT_FOUND`; no puede pasar porque `entry_tag` tiene clave ajena a `tag`, igual que en
  #18.
- Cuando #57 y #60 añadan criterios, `ListEntriesQuery` pasará a implementar `SearchQuery<EntryFilters>` y
  `findPage` recibirá `EntryFilters`; el handler y el controlador solo cambian en esa línea.

### 4. Persistencia (`infrastructure/lessoner-postgresql`)

`EntryPostgresqlAdapter.findPage` en tres sentencias, todas con el mismo predicado:

```kotlin
private fun listedBy(ownerId: OwnerId): BooleanExpression = ENTRY.ownerId.eq(ownerId.value)
```

1. **Recuento**: `select(ENTRY.count()).from(ENTRY).where(listedBy(ownerId))`.
2. **Ids de la página**: `select(ENTRY.id).from(ENTRY).where(...)
   .orderBy(ENTRY.occurredAt.desc(), ENTRY.createdAt.desc(), ENTRY.id.desc()).offset(page * size).limit(size)`.
   Sin unir `entry_tag`, así que `offset/limit` van a SQL.
3. **Entradas con etiquetas**: si hay ids, `selectFrom(ENTRY).distinct().leftJoin(ENTRY.tagIds).fetchJoin()
   .where(ENTRY.id.in(ids))`, y se reordenan en memoria según la lista de ids del paso 2.

Con la lectura de etiquetas de `TaggedEntries` son cuatro sentencias por página, sea cual sea su tamaño; con la
página vacía, dos. `totalPages = ceilDiv(totalElements, size)`, como en #24.

Alternativas descartadas: `@BatchSize` sobre `tagIds` (cambia la carga de todas las lecturas de `EntryDb`) y una
consulta nativa con `array_agg` (duplica el mapeo de `EntryMapper`).

`listedBy` es el punto de extensión: #57 y #60 le añadirán condiciones (`and(...)`) a partir de `EntryFilters`, y el
recuento y la página las heredan.

### 5. Índice

Migración `V202611241000__add_entry_owner_occurred_at_index.sql`, con marca posterior a
`V202611231200__add_entry_deleted_at.sql` (la última de `main`; Flyway rechaza migraciones fuera de orden):

```sql
CREATE INDEX ix_entry_owner_occurred_at
    ON entry (owner_id, occurred_at DESC, created_at DESC, id DESC);
```

Cubre el `WHERE owner_id = ?` y el `ORDER BY` completo del paso 2 y el recuento por propietario. Sin
`CONCURRENTLY`: la tabla es pequeña y Flyway ejecuta la migración en una transacción.

### 6. API REST (`api-rest`)

- `EntriesController.listEntries(page, size)`: `ListEntriesQuery(page, size)` → caso de uso → `EntryPageDTO` con
  `items` mapeados por `EntryRestMapper.toDto(TaggedEntry)`. El mapeo de la página va en `EntryRestMapper`
  (`toPageDto(SearchResult<TaggedEntry>)`), como `ClassSessionRestMapper` en #24.
- `@Min`/`@Max` generados sobre `page` y `size` → `ConstraintViolationException` → `400 VALIDATION_ERROR` por
  `handleConstraintViolation`; `page=abc` → `handleTypeMismatch`. No hace falta código nuevo de errores.

## Risks / Trade-offs

- [Entradas registradas o borradas mientras se pagina desplazan el `offset`] → la SPA invalida y vuelve a pedir todas
  las páginas tras cada cambio propio y descarta `id` repetidos (§2). Con un único usuario no hay cambios ajenos.
- [Reordenar en memoria la tercera consulta] → se ordena por la posición del id en la lista del paso 2, cubierto por
  un test con entradas de la misma `occurredAt`.
- [Contrato que crecerá con #57 y #60] → parámetros opcionales: no rompe a la SPA de #17.

## Migration Plan

Índice nuevo sin cambios de datos. Rollback: `DROP INDEX ix_entry_owner_occurred_at` y retirar la operación (la SPA
de #17 depende de ella).
