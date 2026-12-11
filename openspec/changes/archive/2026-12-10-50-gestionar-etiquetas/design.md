## Context

- `main` tiene el catálogo y el listado de `47-catalogo-etiquetas`: agregado `Tag` (`id`, `ownerId`, `name`, `color`,
  `createdAt`), `TagName` (recorte, 1–40), `TagColor`, `TagUsage` + `TagRanking.byUsage`, puerto `TagRepository`
  (`claimInitialCatalog`, `saveAll`, `findAllByIds`, `findUsages`), `TaggedEntries` (valida ids → `TAG_NOT_FOUND` y
  carga las etiquetas de las entradas) y `GET /api/tags`.
- Tabla `tag` con índice único `uk_tag_owner_name (owner_id, lower(name))`, que distingue tildes; `entry_tag`
  referencia `tag(id)`. La búsqueda de entradas (`V202611261000__add_entry_search.sql`) ya define
  `lessoner_fold(text)` (`lower(unaccent(...))`, `IMMUTABLE`). `EntryDb`
  tiene `@SQLRestriction("deleted_at is null")`, así que los recuentos de uso ya ignoran las entradas en la papelera.
- Las entradas guardan ids de etiqueta: renombrar se ve en todas sin tocar `entry_tag`. La búsqueda por texto compara
  con el nombre de la etiqueta en el momento de la consulta.
- El filtro por etiquetas (`EntryPostgresqlAdapter.taggedWithAny`) y el resumen de clase
  (`GetClassSessionSummaryHandler` → `ClassSessionSummary.topTags`) usan las etiquetas de las entradas.
- El color: la SPA dejó de usarlo (spa-lessoner#68, decisión `8755a518`) y #127 dejó fuera de alcance quitarlo del
  backend. La spec `tags` y el contrato siguen exigiendo `color` en cada etiqueta.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende la `[FE]` reinalx/spa-lessoner#16, con `GET /api/tags` ampliado de forma
  aditiva.
- Borrado lógico sin tocar `entry_tag`: recuperar es quitar una marca.
- Que las reglas de nombre, unicidad y «qué etiquetas se pueden asignar» vivan en el dominio, probadas sin Spring.

**Non-Goals:**
- Quitar `color` del backend (ver §2).
- Purga física de etiquetas eliminadas.

## Decisions

### 1. Contrato (`apis/openapi/lessoner/`)

`v1/components/tags/components.yml`:
- `TagOverview`: `allOf` `Tag` + `entryCount` (`integer`, `int64`, `minimum: 0`, obligatorio). `Tag` no cambia: sigue
  siendo lo que va dentro de `Entry.tags`, sin recuentos.
- `TagNameRequest`: `name` obligatorio, `minLength: 1`, `maxLength: 30`, `pattern: '[\s\S]*\S[\s\S]*'` (como los
  textos de `RegisterEntryRequest`). Lo usan crear y renombrar.
- `TagNameConflictProblem`: `allOf` `Problem` + `details { tagId (uuid), name }`, ambos obligatorios.
- Parámetro `TagId` (`path`, `uuid`).

Paths (todos con `security` de sesión; los de escritura, también `csrfHeader`):

| Método y path | operationId | Respuestas |
|---|---|---|
| `GET /tags` | `listTags` | `200` `TagOverview[]` (antes `Tag[]`), `401`, `500` |
| `GET /tags/deleted` | `listDeletedTags` | `200` `TagOverview[]`, `401`, `500` |
| `POST /tags` | `createTag` | `201` `TagOverview` (creada), `200` `TagOverview` (recuperada), `400`, `401`, `403`, `409` `TagNameConflictProblem` (`TAG_NAME_IN_USE`), `500` |
| `PATCH /tags/{tagId}` | `renameTag` | `200` `TagOverview`, `400`, `401`, `403`, `404` `Problem` (`TAG_NOT_FOUND`), `409` `TagNameConflictProblem` (`TAG_NAME_IN_USE` o `TAG_NAME_DELETED`), `500` |
| `DELETE /tags/{tagId}` | `deleteTag` | `204`, `400`, `401`, `403`, `404` `Problem` (`TAG_NOT_FOUND`), `500` |

Ficheros: `tags.yml` (GET y POST), `tags-detail.yml` (PATCH y DELETE) y `tags-deleted.yml`. `/tags/deleted` y
`/tags/{tagId}` no chocan: el primero solo tiene `GET` y el segundo no lo tiene.

- **`200` frente a `201` en `POST`** en lugar de un campo `recovered`: el código ya dice qué ha pasado y la SPA solo
  necesita la etiqueta. Alternativa descartada: `409` al crear con el nombre de una eliminada y un endpoint
  `/restore`; obligaría a la SPA a dos peticiones para algo que el usuario hace con un botón.
- **`GET /tags/deleted`** en lugar de un parámetro `?deleted=true` en `/tags`: el listado principal no cambia de forma
  ni de orden, y el de eliminadas ordena por nombre. Lo necesita el aviso «Recuperarás «X» con sus N entradas» y el
  error «Ya tuviste una etiqueta «X»» mientras se escribe (diseño, mesa H48-Editar-movil).
- **`TAG_NAME_DELETED` separado de `TAG_NAME_IN_USE`**: la SPA muestra mensajes distintos.

### 2. Color de las etiquetas nuevas

Las etiquetas que crea el propietario se guardan con `SLATE`, fijo, y la petición no lleva color. No se construye nada
sobre el color: no hay reparto de paleta ni regla de «menos usado». Se mantiene porque el contrato vigente exige
`color` en `Tag` y la columna es `NOT NULL`; quitarlo del modelo, de la migración y del contrato es un cambio aparte
(recomendado como issue de deuda, fuera de esta historia, igual que lo dejó fuera #127). Alternativa descartada:
quitarlo aquí, que ampliaría el alcance a `Entry.tags`, `ClassSessionSummary.topTags` y al catálogo.

### 3. Dominio (`domain/tag`)

- `TagName.of(raw)`: recorta, reduce las series de espacios interiores a uno y exige 1–30 caracteres
  (`MAX_LENGTH = 30`). El `DomainGenerator` de `TagName` se ajusta a 30. La comparación de nombres (sin mayúsculas
  ni tildes) no se repite en Kotlin: la hace la base de datos con `lessoner_fold`, la misma función que usa la
  búsqueda y el índice único (§5), para que la regla viva en un solo sitio y no haya dos plegados que discrepen
  (por ejemplo, en ligaduras o caracteres que `unaccent` trata y `java.text.Normalizer` no).
- `Tag` gana `deletedAt: Instant?` e `isDeleted`, y métodos que devuelven copia: `rename(name)`, `delete(now)` (si ya
  está eliminada, se devuelve igual) y `recover()`. `Tag.create(ownerId, name, now)` fija `TagColor.SLATE`; el
  catálogo sigue usando la sobrecarga con color. `restore(...)` (rehidratación) recibe `deletedAt`.
- `TagAssignment.missing(requested, found, kept = emptySet())`: ids pedidos que no están en `found` o que están
  eliminados y no están en `kept`. Es la regla de «se puede quitar, no volver a poner», con test propio.
- `ClassSessionSummary.topTags` descarta las etiquetas eliminadas antes de ordenar.
- `ErrorCode`: `TAG_NAME_IN_USE(409)` y `TAG_NAME_DELETED(409)`.

### 4. Casos de uso (`application`)

- Puerto `TagRepository`: `findById(ownerId, id)` y `findByName(ownerId, name)` (sin distinguir mayúsculas ni
  tildes, incluye eliminadas), `save(tag)`, `countEntries(ownerId, tagId)`, y `findUsages(ownerId, deleted: Boolean)` en lugar de
  `findUsages(ownerId)`. `findAllByIds` devuelve también las eliminadas.
- `ports/input/commands/createtag`: `CreateTagCommand(name)` → `TagCreation(usage: TagUsage, recovered: Boolean)`.
  Busca por nombre: no existe → `Tag.create` y `entryCount 0`; existe eliminada → `recover()` y su recuento; existe
  activa → `TAG_NAME_IN_USE` con `details`.
- `ports/input/commands/renametag`: `RenameTagCommand(tagId, name)` → `TagUsage`. `TAG_NOT_FOUND` si no existe o está
  eliminada; si `findByName` devuelve otra etiqueta, `TAG_NAME_IN_USE` o `TAG_NAME_DELETED` según esté eliminada; si
  es la misma (cambio de mayúsculas o tildes), renombra.
- `ports/input/commands/deletetag`: `DeleteTagCommand(tagId)`. `TAG_NOT_FOUND` si no existe; si ya está eliminada, no
  escribe.
- `ports/input/queries/listtags` devuelve `List<TagUsage>` (activas, en el orden de `TagRanking`);
  `ports/input/queries/listdeletedtags` devuelve las eliminadas por `Tag.BY_NAME`.
- `TaggedEntries`: `assignable(ownerId, ids, kept = emptySet())` (sustituye a `tagsOf` en el alta y la edición; lanza
  `TAG_NOT_FOUND` con `TagAssignment.missing`) y `of(...)`/`tagsOf` para mostrar, que incluyen eliminadas.
  `EditEntryHandler` pasa `kept = entry.tagIds`; `RegisterEntryHandler`, nada.
- Todos con `CurrentOwner` y transaccionales los comandos; el `Clock` da `deletedAt`.

### 5. Persistencia

- Migración `V202612031000__manage_tags.sql`:
  - `ALTER TABLE tag ADD COLUMN deleted_at TIMESTAMPTZ;`
  - `DROP INDEX uk_tag_owner_name;` y `CREATE UNIQUE INDEX uk_tag_owner_folded_name ON tag (owner_id,
    ${flyway:defaultSchema}.lessoner_fold(name));`. Va después de `V202611261000__add_entry_search.sql`, que crea la
    función. Los 12 nombres del catálogo no colisionan al plegarlos, así que el índice se crea sin limpiar datos.
  - El índice incluye las eliminadas: garantiza que un nombre eliminado no lo ocupa otra etiqueta.
  `name VARCHAR(40)` no se toca (el límite de 30 es del dominio).
- `TagDb.deletedAt`; `TagJpaRepository`: `findByName` como consulta nativa con
  `lessoner_fold(name) = lessoner_fold(:name)` y `owner_id = :ownerId` (usa el índice),
  `findUsages(ownerId, deleted)` con la misma subconsulta de recuento y `t.deletedAt is null` / `is not null`, y
  `countEntries`.
- Filtro por etiquetas: la subconsulta de `taggedWithAny` se restringe a etiquetas no eliminadas (join con `tag` y
  `deleted_at is null`), para que una eliminada no filtre nada, como ya decía el escenario «Etiqueta inexistente».
- No se usa `@SQLRestriction` en `TagDb`: las entradas tienen que seguir cargando sus etiquetas eliminadas.

### 6. API REST

`TagsController` implementa `TagsApi` con los cinco métodos; `TagRestMapper` mapea `TagUsage` → `TagOverviewDTO` y
`createTag` responde `201` o `200` según `TagCreation.recovered`. Los errores salen por `GlobalExceptionHandler`
(`FunctionalException` con `details`).

## Risks / Trade-offs

- [Dos creaciones simultáneas del mismo nombre (dos dispositivos)] → el índice único impide el duplicado; la segunda
  petición termina en `500`, y la SPA lo trata como error al guardar. Aceptable con un solo usuario; no se añade
  traducción de la violación del índice.
- [Comparar sin tildes depende de `unaccent`] → la extensión ya es obligatoria desde la búsqueda de entradas; el
  `TagRepositoryIT` cubre «Gramatica»/«Gramática» contra PostgreSQL real.
- [Bajar el máximo de 40 a 30 caracteres] → los 12 nombres del catálogo caben y aún no hay forma de crear otros, así
  que no hay datos que migrar.
- [`SLATE` para todas las nuevas] → coincide con Ortografía; la SPA no pinta colores, así que no se ve. Queda como
  deuda hasta quitar `color`.
- [La búsqueda por texto sigue encontrando entradas por el nombre de una etiqueta eliminada] → coherente con que la
  entrada la sigue mostrando; no se cambia.

## Migration Plan

Migración aditiva (columna nullable). Sin datos que transformar. Rollback: la columna puede quedarse; el código
anterior la ignora.
