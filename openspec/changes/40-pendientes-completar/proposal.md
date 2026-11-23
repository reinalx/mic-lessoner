## Why

La historia [reinalx/mic-lessoner#38](https://github.com/reinalx/mic-lessoner/issues/38) pide ver de un vistazo cuántas
entradas quedan por completar (contador en la navegación y banda de Registros) y abrir un listado con todas ellas para
completarlas. Hoy el backend solo sabe cuántas pendientes tiene cada clase (`pendingCount` de #24) y el listado
general de #54 no filtra. Esta subtarea, [reinalx/mic-lessoner#40](https://github.com/reinalx/mic-lessoner/issues/40),
publica lo que necesita la `[FE]` [reinalx/spa-lessoner#13](https://github.com/reinalx/spa-lessoner/issues/13).

Sigue la propuesta funcional acordada (`<!-- functional-brief: 38 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#39](https://github.com/reinalx/mic-lessoner/issues/39) (página «#38 Ver mis entradas
pendientes» del canvas «Lessoner · Sistema visual»).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `entries`:
  - `GET /api/entries` (`listEntries`, de #54) gana el parámetro opcional `pending` (booleano): `true` solo las
    pendientes; `false` solo las completas; sin él, todas, exactamente como en #54. Ruta, orden (de la más reciente a
    la más antigua) y forma de la respuesta no cambian, como prevé el requisito «Listado ampliable con filtros y
    búsqueda» de #54.
  - `GET /api/entries/pending/count` (`countPendingEntries`) → `200 PendingEntryCount { count }`; `401` sin sesión.
- Un único criterio de «pendiente» en la persistencia, el mismo que `Entry.isPending` (le falta la explicación **o**
  no tiene etiquetas), compartido por el filtro, el recuento y el campo `pending` de cada entrada. Así, completar una
  entrada desde cualquier sitio (`PATCH /api/entries/{id}`: «Editar entrada», el flujo de pendientes, el detalle de
  #61) la saca del filtro y baja el recuento sin más cambios.
- El criterio sirve tal cual al filtro «pendientes de completar» de #55/#57 y no depende del tipo de entrada, así que
  las mejoras de #29/#31 quedarán incluidas.
- «De la más antigua a la más reciente» lo resuelve la SPA: necesita todas las pendientes para el «1 de N» de
  «Completarlas todas», las pide todas y les da la vuelta (ver design.md §1).

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas`, `77-asignar-clase-entrada` y
  `54-ver-entradas-tabla`): filtrar el listado por pendientes y contar las pendientes. La capacidad llega con changes
  aún sin archivar; este change solo añade requisitos (`ADDED`).

## Impact

- **API**: `v1/services/entries/entries.yml` (`get` gana `pending`), fichero nuevo
  `v1/services/entries/entries-pending-count.yml` registrado como `/entries/pending/count` en `openapi-rest.yml`, y
  `PendingEntryCount` en `v1/components/entries/components.yml`. `Entry` y `EntryPage` no cambian.
- **Módulos**: `application` (`EntryFilters`, `ListEntriesQuery` como `SearchQuery<EntryFilters>`, consulta nueva
  `CountPendingEntries`, `EntryRepository.count`), `infrastructure/lessoner-postgresql` (predicado `listedBy` con el
  criterio de pendiente), `api-rest` (`EntriesController`) y `boot` (IT). `domain` sin cambios: la regla ya está en
  `Entry.isPending`.
- **Base de datos**: sin migraciones. Sirven el índice `ix_entry_owner_occurred_at` de #54 y la clave primaria
  `(entry_id, tag_id)` de `entry_tag`.
- **Dependencias entre PRs**: va apilada sobre la rama de reinalx/mic-lessoner#54 (`GET /api/entries`, `EntryPage`,
  `findPage`, `listedBy` y el índice), aún sin aprobar.
- **SPA**: [reinalx/spa-lessoner#13](https://github.com/reinalx/spa-lessoner/issues/13) consume este contrato tal cual.

## Fuera de alcance

- Completar automáticamente, recordatorios o notificaciones de pendientes (historia #38).
- Marcar una entrada como «no necesita más»: solo deja de estar pendiente al completarla.
- El filtro «pendientes de completar» en Registros y el resto de filtros: #55/#57 (reutilizan `pending`).
- Cambiar el orden del listado: sigue fijo, como en #54.
- El tipo de entrada (error o mejora): #29/#31. El criterio de pendiente no depende de él.
- Cambios en la edición (`PATCH /api/entries/{id}`): ya recalcula `pending`.
