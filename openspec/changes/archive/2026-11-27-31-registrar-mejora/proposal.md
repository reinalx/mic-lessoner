## Why

La historia [reinalx/mic-lessoner#29](https://github.com/reinalx/mic-lessoner/issues/29) pide registrar también frases
que eran correctas pero mejorables («mejoras»), con los mismos campos que un error, distinguirlas en listados y detalle,
contarlas aparte en las clases y poder cambiar el tipo de una entrada ya registrada. Hoy el backend no tiene tipo de
entrada: toda entrada cuenta como error e `improvementCount` es siempre `0`. Esta subtarea,
[reinalx/mic-lessoner#31](https://github.com/reinalx/mic-lessoner/issues/31), añade el tipo que consume la `[FE]`
[reinalx/spa-lessoner#10](https://github.com/reinalx/spa-lessoner/issues/10).

Sigue la propuesta funcional acordada (v2, `<!-- functional-brief: 29 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#30](https://github.com/reinalx/mic-lessoner/issues/30).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `entries`:
  - Nuevo esquema `EntryType`: `ERROR` o `IMPROVEMENT`.
  - `Entry` gana `type` (obligatorio en la respuesta). Lo devuelven el alta, la edición, las entradas de una clase y,
    cuando exista, el listado de #54 y el detalle de #63, porque todos usan `Entry`.
  - `RegisterEntryRequest` gana `type` opcional: ausente o `null`, la entrada es un error.
  - `EditEntryRequest` gana `type` opcional: ausente o `null`, conserva el tipo; un valor lo cambia.
  - Un valor que no es `ERROR` ni `IMPROVEMENT` → `400 VALIDATION_ERROR` con `type` en `errors`. Sin errores nuevos.
- Dominio: `EntryType` y `Entry.type`, con `ERROR` por defecto al registrar; la edición puede cambiarlo y, si cambia,
  actualiza `updatedAt`.
- Idempotencia del alta: el tipo forma parte de la huella; repetir la clave con otro tipo → `409
  IDEMPOTENCY_KEY_REUSED`.
- Contadores de clase: `errorCount` e `improvementCount` cuentan por tipo en las entradas de una clase, en su resumen y
  en el listado de clases.
- Migración Flyway: columna `entry.type`, `ERROR` en las entradas que ya existían.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas` y `77-asignar-clase-entrada`):
  registrar y editar el tipo de una entrada, y devolverlo. Este change solo añade requisitos (`ADDED`).
- `class-sessions` (de `18-entradas-clase-activa`, `21-finalizar-sesion-clase` y `24-listado-clases`): los contadores
  de errores y mejoras dejan de ser «todo error» y cuentan por tipo (`MODIFIED` del requisito de #18 y un `ADDED` para
  el resumen y el listado).

## Impact

- **API**: `apis/openapi/lessoner/v1/components/entries/components.yml` (`EntryType`, `Entry.type`,
  `RegisterEntryRequest.type`, `EditEntryRequest.type`) y la descripción de `errorCount` e `improvementCount` en
  `v1/components/class-sessions/components.yml`; descripciones de `entries.yml` y `entries-detail.yml`. Sin rutas
  nuevas. Cambio compatible: los clientes que no envían `type` siguen registrando errores.
- **Módulos**: `domain` (`EntryType`, `Entry`, `EntryEdit`, `EntryCounts`), `application` (`RegisterEntryCommand`,
  `EditEntryCommand` y sus handlers), `infrastructure/lessoner-postgresql` (`EntryDb`, `EntryMapper`, migración),
  `api-rest` (`EntryRestMapper`) y `boot` (tests de integración).
- **Base de datos**: columna nueva en `entry`; sin índice (lo decidirá #57 con sus filtros).
- **Dependencias entre PRs**: lo que toca ya está en `main`. Sale de `main`. Si `54-ver-entradas-tabla` se mergea antes,
  su `EntryPage` incluye `type` sin cambios porque reutiliza `Entry`.
- **SPA**: [reinalx/spa-lessoner#10](https://github.com/reinalx/spa-lessoner/issues/10) consume este contrato tal cual.

## Fuera de alcance

- Filtrar por tipo: [#55](https://github.com/reinalx/mic-lessoner/issues/55) / [#57](https://github.com/reinalx/mic-lessoner/issues/57).
  Este change deja el tipo en su propia columna para que el filtro sea una condición más de `listEntries` (#54).
- Métricas desglosadas por tipo.
- Detalle de una entrada (`GET /api/entries/{id}`): #63. Devolverá `type` por reutilizar `Entry`.
