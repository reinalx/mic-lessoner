## Context

- `Entry.isPending` (`explanation == null || tagIds.isEmpty()`) ya existe en `domain` y alimenta el campo `pending` de
  `Entry` y los `pendingCount` por clase (`ClassEntryStats`, #21/#24), que se calculan en memoria con las entradas de
  la clase. `Explanation.ofNullable` normaliza el texto en blanco a `null`, así que en base de datos «sin explicación»
  es `explanation IS NULL`.
- `entry_tag (entry_id, tag_id)` con clave primaria; `EntryDb.tagIds` es un `@ElementCollection` sobre esa tabla.
- Este change va encima de reinalx/mic-lessoner#54 (`54-ver-entradas-tabla`), que aporta `GET /api/entries`
  (`listEntries`, `page`/`size`, `EntryPage`), `ListEntriesQuery`/`Handler`, `EntryRepository.findPage`, el predicado
  QueryDSL `listedBy(ownerId)` en `EntryPostgresqlAdapter`, el índice
  `ix_entry_owner_occurred_at (owner_id, occurred_at DESC, created_at DESC, id DESC)` y `EntryRestMapper.toPageDto`.
  Su spec fija el orden («MUST NOT poder cambiarse desde la petición») y prevé criterios como parámetros opcionales
  («Listado ampliable con filtros y búsqueda»); su design prevé que el primer criterio convierta `ListEntriesQuery`
  en `SearchQuery<EntryFilters>`.
- `application/utils/searchs` tiene `SearchQuery<F>` y `SearchResult<T>`.
- Diseño: [#39](https://github.com/reinalx/mic-lessoner/issues/39). La SPA necesita un número para la navegación y la
  banda (en todas las pantallas) y la lista completa de pendientes, de la más antigua a la más reciente, para la
  pantalla «Pendientes» y el «1 de N» de «Completarlas todas».

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende reinalx/spa-lessoner#13.
- Un único criterio de pendiente en SQL, equivalente a `Entry.isPending`, reutilizable por #55/#57.
- El recuento en una sola sentencia, sin cargar entradas ni etiquetas.

**Non-Goals:**
- Lo que proposal.md deja fuera de alcance.
- Cambiar el orden del listado o añadir índices (ver §1 y §5).

## Decisions

### 1. Contrato de API

| Operación | `operationId` | Parámetros | Respuestas |
|---|---|---|---|
| `GET /api/entries` | `listEntries` (de #54) | `page` (≥ 0, `0`), `size` (1..50, `20`) de #54 · `pending` (query, `boolean`, opcional) | `200` `EntryPage` · `400` (`VALIDATION_ERROR`) · `401` · `500` |
| `GET /api/entries/pending/count` | `countPendingEntries` | — | `200` `PendingEntryCount` · `401` · `500` |

Parámetro nuevo en el `get` de `v1/services/entries/entries.yml`:

```yaml
    - name: pending
      in: query
      description: >
        true lists only the pending entries (without explanation or without tags), false only the complete ones.
        Without it, every entry. The order is the same.
      schema: { type: boolean }
```

`v1/services/entries/entries-pending-count.yml` (registrado en `openapi-rest.yml` como `/entries/pending/count`):

```yaml
get:
  tags: [entries]
  operationId: countPendingEntries
  summary: Count the pending entries
  description: >
    Number of entries of the authenticated owner, from any class session or none, that lack their explanation or
    their tags. The same entries that listEntries returns with pending=true.
  responses:
    '200':
      description: The number of pending entries
      content:
        application/json:
          schema: { $ref: '../../components/entries/components.yml#/components/schemas/PendingEntryCount' }
    '401': { $ref: '../../components/errors/components.yml#/components/responses/Unauthorized' }
    '500': { $ref: '../../components/errors/components.yml#/components/responses/InternalServerError' }
```

En `v1/components/entries/components.yml` (y registrado en `openapi-rest.yml`):

```yaml
PendingEntryCount:
  type: object
  required: [count]
  properties:
    count:
      type: integer
      format: int64
      minimum: 0
      description: Pending entries of the owner
```

- **Ruta propia para el recuento** en vez de `GET /api/entries?pending=true&size=1` y leer `totalElements`: la SPA lo
  pide en todas las pantallas (navegación) y así no carga una entrada ni sus etiquetas para tirarlas; es una sola
  sentencia `count`. También se descarta meterlo en `EntryPage`: no todas las páginas lo necesitan.
- `/entries/pending/count` no choca con `/entries/{id}` (tres segmentos frente a dos).
- `pending=false` cuesta lo mismo (el criterio negado) y deja el parámetro con semántica booleana completa para #57.
- **Sin parámetro de orden.** La pantalla «Pendientes» va de la más antigua a la más reciente, pero la spec de #54
  prohíbe cambiar el orden desde la petición. La SPA necesita todas las pendientes de todas formas (el «1 de N» de
  «Completarlas todas» cuenta todas), así que pide las páginas de `pending=true` con `size=50` hasta la última y les
  da la vuelta: como el orden de #54 es total (`occurredAt`, `createdAt`, `id`), el inverso es exactamente el
  ascendente. Alternativas descartadas: un parámetro `order` (contradice #54 y obligaría a cambiar su requisito) y un
  `GET /api/entries/pending` sin paginar (duplica el listado y el criterio no serviría a #57).

### 2. Casos de uso (`application`)

- `ports/output/entry/EntryFilters.kt`: `data class EntryFilters(val pending: Boolean? = null)`. #57 y #60 le añadirán
  campos opcionales.
- `ListEntriesQuery(filters: EntryFilters, page, size) : SearchQuery<EntryFilters>`; `ListEntriesHandler` pasa los
  filtros a `entryRepository.findPage(ownerId, filters, page, size)`. El resto del handler de #54 no cambia.
- `ports/input/queries/countpendingentries/`: `CountPendingEntriesQuery` (`data object`), `CountPendingEntriesUseCase`
  y `CountPendingEntriesHandler` (`@Transactional(readOnly = true)`): `entryRepository.count(currentOwner.get(),
  EntryFilters(pending = true))` → `Long`.
- `EntryRepository.count(ownerId, filters): Long`.
- Sin cambios en `domain`: la regla vive en `Entry.isPending` y el adaptador la traduce a SQL (§3). Un IT compara
  ambos para que no se separen.

### 3. Persistencia (`infrastructure/lessoner-postgresql`)

El predicado de #54 pasa a recibir los filtros:

```kotlin
private fun listedBy(ownerId: OwnerId, filters: EntryFilters): BooleanExpression {
    val owned = ENTRY.ownerId.eq(ownerId.value)
    return when (filters.pending) {
        true -> owned.and(pendingOnly())
        false -> owned.and(pendingOnly().not())
        null -> owned
    }
}

private fun pendingOnly(): BooleanExpression = ENTRY.explanation.isNull.or(ENTRY.tagIds.isEmpty)
```

- `ENTRY.tagIds.isEmpty` sobre el `@ElementCollection` lo traduce Hibernate a `not exists (select 1 from entry_tag
  where entry_id = e.id)`, que usa la clave primaria de `entry_tag`. Si la traducción no fuese esa (se comprueba en el
  IT con el SQL registrado), se usa `JPAExpressions` con la subconsulta explícita.
- `pendingOnly` es el único sitio con el criterio en SQL: el recuento, la página y #57 lo comparten.
- `count(ownerId, filters)`: `select(ENTRY.count()).from(ENTRY).where(listedBy(ownerId, filters))`; la sentencia de
  recuento de `findPage` pasa a reutilizarlo. Las sentencias de ids y de entradas con etiquetas de #54 no cambian
  salvo por el predicado.

### 4. API REST (`api-rest`)

- `EntriesController.listEntries(page, size, pending)`: construye `ListEntriesQuery(EntryFilters(pending), page,
  size)`.
- `EntriesController.countPendingEntries()` → `PendingEntryCountDTO(count)`; inyecta `CountPendingEntriesUseCase`.
- `pending=quizas` → `MethodArgumentTypeMismatchException` → `handleTypeMismatch` → `400 VALIDATION_ERROR` (ya existe
  en `GlobalExceptionHandler`).

### 5. Índices

No hay migración. Con un único propietario y cientos o pocos miles de entradas, el filtro se resuelve con
`ix_entry_owner_occurred_at` (#54) y la comprobación de etiquetas por la clave primaria de `entry_tag`. Un índice
parcial no puede expresar «sin etiquetas» (está en otra tabla) y una columna `pending` desnormalizada obligaría a
mantenerla en cada edición. Se revisará si el volumen crece.

### 6. PRs

Una PR apilada sobre la rama de #54: contrato (primer commit tras el change), casos de uso, persistencia, API e IT.

## Risks / Trade-offs

- [#54 aún sin aprobar ni implementar] → esta PR se apila sobre su rama; si #54 cambia su predicado o su consulta, se
  rebasa. Mientras, la `[FE]` puede trabajar con MSW desde el contrato de este change.
- [El criterio en SQL se separa de `Entry.isPending`] → un IT recorre entradas en los cuatro casos (sin explicación,
  sin etiquetas, sin ambas, completa) y comprueba que el filtro, el recuento y el campo `pending` coinciden.
- [Muchas pendientes obligan a la SPA a pedir varias páginas] → con `size=50`, 100 pendientes son 2 peticiones; es
  un caso raro (las pendientes se completan) y no justifica un endpoint aparte.
- [Recuento y lista consultados en momentos distintos] → pueden diferir unos milisegundos tras una edición; la SPA
  invalida ambos tras cada cambio propio y, con un único usuario, no hay cambios ajenos.

## Migration Plan

Sin cambios de datos ni de esquema. Rollback: retirar el parámetro y la operación (la SPA de #13 depende de ellos).
