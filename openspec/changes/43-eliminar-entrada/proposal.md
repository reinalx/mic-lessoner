## Why

La historia [reinalx/mic-lessoner#41](https://github.com/reinalx/mic-lessoner/issues/41) pide eliminar una entrada
registrada por error, sin confirmación, con «Deshacer» durante 6 segundos, y que la entrada eliminada deje de aparecer
en la tabla, en su clase, en pendientes y en las métricas. Hoy el backend no tiene forma de eliminar entradas. Esta
subtarea, [reinalx/mic-lessoner#43](https://github.com/reinalx/mic-lessoner/issues/43), publica el borrado y su
deshacer, que consume la `[FE]` [reinalx/spa-lessoner#14](https://github.com/reinalx/spa-lessoner/issues/14).

Sigue la propuesta funcional acordada (v2, `<!-- functional-brief: 41 -->`) y las decisiones del diseño aprobado en
[reinalx/mic-lessoner#42](https://github.com/reinalx/mic-lessoner/issues/42) (`<!-- design: 42 -->`).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `entries`:
  - `DELETE /api/entries/{id}` (`deleteEntry`): elimina la entrada del propietario autenticado. `204` sin cuerpo;
    repetir la petición sobre una entrada ya eliminada (y aún recuperable) vuelve a responder `204`.
  - `POST /api/entries/{id}/restore` (`restoreEntry`): deshace la eliminación. `200` con el `Entry` de siempre, con
    todos sus datos como estaban (textos, explicación, etiquetas, clase y fechas); sobre una entrada no eliminada
    también responde `200` con ella.
  - Errores Problem Details: `404 ENTRY_NOT_FOUND` (no existe, es de otro propietario o ya no se puede recuperar),
    `400 VALIDATION_ERROR` (`id` no es un UUID), `401` sin sesión y `403` sin token CSRF.
- Borrado lógico: la entrada se marca como eliminada y deja de existir para todas las lecturas (listado de Registros,
  entradas y contadores de su clase, resumen de clase, listado de clases, uso de etiquetas, edición, detalle, pendientes
  y métricas) sin que cada consulta tenga que acordarse de filtrarla.
- Solo es recuperable la última entrada eliminada: al eliminar otra, la anterior se borra definitivamente (regla «la
  anterior queda eliminada definitivamente»).
- Migración Flyway con la columna `deleted_at` en `entry`.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas` y `77-asignar-clase-entrada`):
  eliminar una entrada, deshacerlo y que las eliminadas no aparezcan ni cuenten en ninguna parte. La capacidad llega
  con changes aún sin archivar; este change solo añade requisitos (`ADDED`).

## Impact

- **API**: `v1/services/entries/entries-detail.yml` gana `delete` (`deleteEntry`); nuevo
  `v1/services/entries/entries-restore.yml` con `post` (`restoreEntry`), registrado en `openapi-rest.yml` como
  `/entries/{id}/restore`. `Entry` no cambia.
- **Módulos**: `application` (comandos `DeleteEntry` y `RestoreEntry`, métodos nuevos en `EntryRepository`),
  `infrastructure/lessoner-postgresql` (columna, restricción global de lectura y sentencias de borrado, restauración y
  purga), `api-rest` (`EntriesController.deleteEntry` y `restoreEntry`) y `boot` (tests de integración). Sin cambios
  en `domain` (ver design.md §2).
- **Base de datos**: columna `deleted_at TIMESTAMPTZ NULL` en `entry`; sin cambios de datos.
- **Dependencias entre PRs**: sale de `main`. Es independiente de #54 (listado), #63 (detalle) y #40 (pendientes): sus
  lecturas excluyen las entradas eliminadas por la restricción global sin tocarlas (design.md §3).
- **SPA**: [reinalx/spa-lessoner#14](https://github.com/reinalx/spa-lessoner/issues/14) consume este contrato tal cual.
- **Backlog**: las métricas ([#67](https://github.com/reinalx/mic-lessoner/issues/67),
  [#70](https://github.com/reinalx/mic-lessoner/issues/70), [#73](https://github.com/reinalx/mic-lessoner/issues/73))
  heredan la exclusión si leen con JPA/QueryDSL; si usan SQL nativo deben filtrar `deleted_at IS NULL`.

## Fuera de alcance

- Papelera o recuperar una entrada más tarde, y eliminar varias a la vez (fuera de alcance de la historia).
- Botones, menú ⋮, `Supr` y aviso «Entrada eliminada · Deshacer»: [reinalx/spa-lessoner#14](https://github.com/reinalx/spa-lessoner/issues/14)
  y, en el detalle, [reinalx/spa-lessoner#20](https://github.com/reinalx/spa-lessoner/issues/20).
- Los 6 segundos de «Deshacer»: los marca la SPA; el servidor permite deshacer hasta que se elimina otra entrada.
- Borrado de etiquetas o clases.
