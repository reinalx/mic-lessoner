## Why

La historia [reinalx/mic-lessoner#71](https://github.com/reinalx/mic-lessoner/issues/71) pide ver en qué tipo de error
se falla más en el periodo elegido en Métricas, cómo cambia cada etiqueta frente al periodo anterior y qué se ha dejado
de fallar, y poder abrir los registros de cada etiqueta. El backend solo tiene el resumen de un periodo
(`GET /api/metrics/summary`, change `67-resumen-periodo`) y el listado de entradas no sabe filtrar las que no tienen
etiquetas. Esta subtarea, [reinalx/mic-lessoner#73](https://github.com/reinalx/mic-lessoner/issues/73), añade el
desglose por etiqueta y ese filtro, y publica el contrato que consume la `[FE]`
[reinalx/spa-lessoner#23](https://github.com/reinalx/spa-lessoner/issues/23).

Sigue la propuesta funcional acordada en #71 (comentario `<!-- functional-brief: 71 -->`), sus criterios de aceptación
y las decisiones del diseño aprobado en [#72](https://github.com/reinalx/mic-lessoner/issues/72) (`<!-- design: 72 -->`):

- solo cuentan los registros de tipo error; un registro con varias etiquetas cuenta en cada una; los que no tienen
  ninguna se agrupan como «Sin etiqueta»;
- se compara con el mismo periodo de comparación que el resumen de #65;
- veredicto por etiqueta: «Sube», «Baja» o «Estable» (variación menor del 10 %), «Nueva» si antes no tenía errores;
- ranking por número de errores (a igualdad, la que más ha subido y después por nombre), con las etiquetas que han
  bajado a 0 al final; las que no tienen errores en ninguno de los dos periodos no aparecen;
- «Dónde más fallo»: las 3 primeras con errores, sin «Sin etiqueta»; «Lo que he mejorado»: hasta 3 etiquetas con al
  menos 3 errores antes y una bajada de más del 10 %, ordenadas por cuántos errores han bajado;
- sin periodo anterior con datos, sin veredictos ni «Lo que he mejorado»;
- al tocar una etiqueta, Registros se filtra por ella (o por «Sin etiqueta»), por las fechas del periodo y por tipo
  «Error».

El alcance inicial de la issue mencionaba `GET /api/metrics/tags`; se sustituye por `GET /api/metrics/errors-by-tag`,
que dice lo que cuenta, y se añade el filtro «sin etiquetas» al listado de entradas, que la historia necesita.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#23):
  - `GET /api/metrics/errors-by-tag?from&to&compareFrom&compareTo&timeZone`, los cinco obligatorios y con los mismos
    tramos que el resumen;
  - respuesta `ErrorsByTag`: los dos tramos, los errores totales de cada uno (`previousErrors` `null` sin datos de
    comparación), el ranking `tags`, `mostErrors` (hasta 3) y `mostImproved` (hasta 3). Cada fila (`TagErrors`) lleva
    la etiqueta (`null` para «Sin etiqueta»), sus errores, los del periodo de comparación y el veredicto
    `UP | DOWN | SAME | NEW` (`null` sin comparación);
  - `400` (`VALIDATION_ERROR`, Problem Details con el campo) y `401`, como el resumen;
  - `GET /api/entries` acepta el parámetro opcional `untagged`: con `true`, también salen las entradas sin etiquetas
    (solas o junto a las de `tagId`, «con cualquiera de ellas»).
- Dominio `metrics`: recuentos por etiqueta, regla del veredicto con tolerancia del 10 %, orden del ranking y
  destacados.
- Caso de uso `GetErrorsByTag` (query CQRS) y una consulta nueva en `MetricsRepository`: errores por etiqueta y sin
  etiqueta en un tramo.
- Filtro `untagged` en `EntryFilters` y en la consulta del listado de entradas.
- Operación `getErrorsByTag` en `MetricsController`, `untagged` en `EntriesController` y tests de integración en
  `boot`.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `metrics`: añade los errores por etiqueta. La capacidad la crea `67-resumen-periodo`, ya mergeado y aún sin archivar
  (su delta está en `openspec/changes/67-resumen-periodo/`); este change solo añade requisitos.
- `entries`: el filtro por etiquetas del listado admite las entradas sin etiquetas.

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (path y esquemas), `v1/services/metrics/metrics-errors-by-tag.yml`,
  `v1/components/metrics/components.yml` y el parámetro `untagged` en `v1/services/entries/entries.yml`. La SPA lo
  sincroniza con `npm run api:sync`.
- `domain/metrics`, `application` (query `geterrorsbytag`, `MetricsRepository`, `EntryFilters`),
  `infrastructure/lessoner-postgresql` (`MetricsPostgresqlAdapter`, `EntryPostgresqlAdapter`), `api-rest`
  (`MetricsController`, `MetricsRestMapper`, `EntriesController`, `EntryRestMapper`) y `boot` (IT).
- Sin migraciones: bastan `ix_entry_owner_occurred_at` y la clave de `entry_tag`.
- `GET /api/metrics/summary` no cambia; `GET /api/entries` solo gana un parámetro opcional (compatible).
- Toca los mismos ficheros de métricas que `70-evolucion-errores` (#70, aún sin implementar): si se trabajan a la vez,
  esta rama se apila sobre la de #70 para evitar conflictos.

## Fuera de alcance

- La evolución de cada etiqueta en el tiempo, comparar etiquetas entre sí, crear o editar etiquetas desde Métricas y
  contar las mejoras por etiqueta (fuera de alcance de la historia).
- Las etiquetas eliminadas: no aparecen en el desglose, igual que en el catálogo, en los filtros de Registros y en el
  resumen de una clase.
- Caché o tablas precalculadas de métricas.
