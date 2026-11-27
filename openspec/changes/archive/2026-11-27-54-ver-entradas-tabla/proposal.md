## Why

La historia [reinalx/mic-lessoner#52](https://github.com/reinalx/mic-lessoner/issues/52) pide ver todas las entradas,
de la más reciente a la más antigua, con su fecha, tipo, frase original, forma correcta, explicación, etiquetas y si
están pendientes, cargándose por tandas sin esperar a que lleguen todas. Hoy el backend solo lista entradas dentro de
una clase (`GET /api/class-sessions/{id}/entries`, #18, sin paginar). Esta subtarea,
[reinalx/mic-lessoner#54](https://github.com/reinalx/mic-lessoner/issues/54), publica el listado paginado de todas las
entradas del propietario que consume la `[FE]` [reinalx/spa-lessoner#17](https://github.com/reinalx/spa-lessoner/issues/17).

Sigue la propuesta funcional acordada (v2, `<!-- functional-brief: 52 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#53](https://github.com/reinalx/mic-lessoner/issues/53) (mesas `H52-*`, comentario
`<!-- design: 53 -->`): orden fijo por fecha, sin filtros (#55) ni búsqueda (#58), que llegarán sobre este mismo
endpoint.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `entries`:
  - `GET /api/entries` (`listEntries`): página de las entradas del propietario autenticado, de todas sus clases y de
    ninguna, ordenadas por `occurredAt` descendente y, a igualdad, por `createdAt` e `id` descendentes. Parámetros
    `page` (desde 0, `0` por defecto) y `size` (1 a 50, `20` por defecto).
  - Responde `200` con `EntryPage { items: Entry[], page, size, totalElements, totalPages }`; cada elemento es el
    `Entry` que ya devuelven `POST /api/entries` y `PATCH /api/entries/{id}` (con `pending`, `tags` ordenadas por
    nombre y `classSessionId`), sin cambiarlo.
  - `400 VALIDATION_ERROR` si `page` o `size` no son válidos; `401` sin sesión.
- Consulta CQRS `ListEntries` con un número fijo de consultas SQL por página, sin consultas por entrada.
- Migración Flyway con el índice para listar las entradas de un propietario por fecha.
- El listado se construye con un predicado QueryDSL único por propietario al que los filtros de #57 y la búsqueda de
  #60 añadirán condiciones y parámetros de consulta, sin cambiar la ruta, el orden ni la forma de la respuesta.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas` y `77-asignar-clase-entrada`):
  listar todas las entradas del propietario por páginas. La capacidad llega con changes aún sin archivar; este change
  solo añade requisitos (`ADDED`).

## Impact

- **API**: `apis/openapi/lessoner/v1/services/entries/entries.yml` gana `get` (`listEntries` en `EntriesApi`);
  `v1/components/entries/components.yml` gana `EntryPage`, registrado en `openapi-rest.yml`. `Entry` no cambia.
- **Módulos**: `application` (consulta `ListEntries`, método `findPage` en `EntryRepository`; reutiliza
  `SearchResult` y `TaggedEntries`), `infrastructure/lessoner-postgresql` (QueryDSL e índice), `api-rest`
  (`EntriesController.listEntries` y mapeo a `EntryPageDTO`) y `boot` (tests de integración). Sin cambios en `domain`:
  `Entry.isPending` y el orden de etiquetas ya existen.
- **Base de datos**: índice nuevo en `entry`; sin cambios de tablas.
- **Dependencias entre PRs**: todo lo que reutiliza (`Entry`, `entry_tag`, `TaggedEntries`, `SearchResult`,
  `handleConstraintViolation`) ya está en `main`. Sale de `main`.
- **SPA**: [reinalx/spa-lessoner#17](https://github.com/reinalx/spa-lessoner/issues/17) consume este contrato tal cual.
- **Backlog**: [#57](https://github.com/reinalx/mic-lessoner/issues/57) (filtros) y
  [#60](https://github.com/reinalx/mic-lessoner/issues/60) (búsqueda) añaden parámetros de consulta a `listEntries`;
  `totalElements` ya les da «cuántos resultados hay». El tipo de entrada llega con
  [#31](https://github.com/reinalx/mic-lessoner/issues/31) como un campo más de `Entry`.

## Fuera de alcance

- Filtros por fecha, tipo, etiquetas, clase o pendientes: [#57](https://github.com/reinalx/mic-lessoner/issues/57).
- Búsqueda por texto: [#60](https://github.com/reinalx/mic-lessoner/issues/60).
- Detalle de una entrada (`GET /api/entries/{id}`): [#63](https://github.com/reinalx/mic-lessoner/issues/63).
- Eliminar una entrada y deshacerlo: [#43](https://github.com/reinalx/mic-lessoner/issues/43).
- Recuento de pendientes para la banda y la navegación: [#40](https://github.com/reinalx/mic-lessoner/issues/40).
- El tipo de entrada (error o mejora): [#31](https://github.com/reinalx/mic-lessoner/issues/31). Hasta entonces la SPA
  pinta toda entrada como error, como en #18 y #21.
- Cambiar el orden: la historia lo deja fijo.
- Agrupar por días: lo hace la SPA con la zona del dispositivo; el servidor no necesita `timeZone`.
