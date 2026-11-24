## Why

La historia [reinalx/mic-lessoner#55](https://github.com/reinalx/mic-lessoner/issues/55) pide filtrar las entradas de
«Registros» por periodo, tipo, etiquetas, clase y pendientes, combinando los filtros y viendo cuántos resultados hay.
El listado de [#54](https://github.com/reinalx/mic-lessoner/issues/54) (`GET /api/entries`) solo filtra por
pendientes ([#40](https://github.com/reinalx/mic-lessoner/issues/40)). Esta subtarea,
[reinalx/mic-lessoner#57](https://github.com/reinalx/mic-lessoner/issues/57), añade el resto de filtros que consume la
`[FE]` [reinalx/spa-lessoner#18](https://github.com/reinalx/spa-lessoner/issues/18).

Sigue la propuesta funcional acordada (`<!-- functional-brief: 55 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#56](https://github.com/reinalx/mic-lessoner/issues/56) (`<!-- design: 56 -->`).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`): `GET /api/entries`
  (`listEntries`) gana parámetros opcionales, todos combinables entre sí (Y) y con `pending` de #40:
  - `occurredFrom` y `occurredTo` (fechas `AAAA-MM-DD`, ambas incluidas) con `timeZone` (zona IANA del dispositivo,
    obligatoria si llega alguna fecha). Con una sola fecha, el periodo queda abierto por el otro lado.
  - `type`: `ERROR` o `IMPROVEMENT` (el `EntryType` de #31).
  - `tagId` (repetible, hasta 50): entradas con **cualquiera** de esas etiquetas.
  - `classSession`: el id de una clase o `none` (entradas sin clase).
  - `400 VALIDATION_ERROR` con el campo en `errors` si `occurredTo` es anterior a `occurredFrom`, falta o no vale
    `timeZone`, una fecha, un tipo, una etiqueta o una clase no tienen formato válido, o hay más de 50 etiquetas.
  - Una etiqueta o clase que no existe o es de otro propietario no da error: simplemente no coincide con ninguna entrada.
- Ruta, orden (de la más reciente a la más antigua), paginación y `EntryPage` no cambian; `totalElements` cuenta las
  entradas que cumplen todos los filtros (el «N entradas» y el «Ver N entradas» de la SPA).
- El predicado único del listado (`listedBy`, de #54/#40) gana una condición por filtro; #60 (búsqueda por texto) le
  añadirá la suya del mismo modo.
- Sin migraciones: los índices existentes cubren los filtros (design.md §5).

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas`, `77-asignar-clase-entrada`,
  `54-ver-entradas-tabla`, `40-pendientes-completar` y `31-registrar-mejora`): filtrar el listado por periodo, tipo,
  etiquetas y clase, combinados entre sí y con pendientes. La capacidad llega con changes aún sin archivar; este change
  solo añade requisitos (`ADDED`).

## Impact

- **API**: `apis/openapi/lessoner/v1/services/entries/entries.yml` (parámetros nuevos de `get`). Sin esquemas ni rutas
  nuevas; reutiliza `EntryType` de #31 como parámetro.
- **Módulos**: `application` (`EntryFilters` gana `period`, `type`, `tagIds` y `classSession`; `OccurrencePeriod` y
  `ClassSessionFilter`), `infrastructure/lessoner-postgresql` (`listedBy`), `api-rest` (`EntriesController` y su
  traducción de parámetros) y `boot` (IT). `domain` sin cambios.
- **Base de datos**: sin cambios.
- **Dependencias entre PRs**: va apilada sobre la rama de reinalx/mic-lessoner#40 (que va sobre #54) y necesita la
  columna `entry.type` de reinalx/mic-lessoner#31. Ninguna está aprobada todavía.
- **SPA**: [reinalx/spa-lessoner#18](https://github.com/reinalx/spa-lessoner/issues/18) consume este contrato tal cual.

## Fuera de alcance

- Búsqueda por texto: [#58](https://github.com/reinalx/mic-lessoner/issues/58) / [#60](https://github.com/reinalx/mic-lessoner/issues/60).
- Guardar filtros con nombre o recordarlos en el servidor: los recuerda la SPA mientras está abierta.
- Calcular los atajos «Esta semana», «Este mes» y «Últimos 3 meses»: la SPA los traduce a fechas.
- Varias clases a la vez (la historia acuerda una sola) y excluir etiquetas o tipos.
- Cambiar el orden del listado o un endpoint de recuento aparte (design.md §4).
