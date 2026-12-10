## Why

La historia [reinalx/mic-lessoner#65](https://github.com/reinalx/mic-lessoner/issues/65) pide ver los indicadores
clave de un periodo comparados con el periodo anterior, para saber de un vistazo si el estudiante mejora. Hoy el
backend no tiene ningún endpoint de métricas. Esta subtarea,
[reinalx/mic-lessoner#67](https://github.com/reinalx/mic-lessoner/issues/67), añade el resumen de un periodo frente a
otro y publica el contrato que consume la `[FE]` [reinalx/spa-lessoner#21](https://github.com/reinalx/spa-lessoner/issues/21).

Sigue la propuesta funcional acordada en #65 (comentario `<!-- functional-brief: 65 -->`), sus criterios de aceptación
y las decisiones del diseño aprobado en [#66](https://github.com/reinalx/mic-lessoner/issues/66)
(`<!-- design: 66 -->`):

- indicadores: media de errores por clase (principal), total de errores, total de mejoras, número de clases y
  proporción entre errores y mejoras; cada uno con su valor anterior y la diferencia, sin porcentajes;
- la media solo cuenta las clases terminadas y sus errores; una clase terminada sin errores cuenta como clase; la
  clase en curso suma ya en los totales, pero no en la media ni en el número de clases;
- solo se juzga «a mejor / a peor» en errores, media y proporción; si los dos tramos no duran lo mismo, el total de
  errores no se juzga (la media y la proporción sí);
- sin datos en el periodo de comparación no hay variación; sin clases terminadas la media no tiene valor.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#21):
  - recurso nuevo `metrics` (tag y ficheros `v1/services/metrics/` y `v1/components/metrics/`);
  - `GET /api/metrics/summary?from&to&compareFrom&compareTo&timeZone`, con los cinco parámetros obligatorios. El
    cliente manda siempre los dos tramos ya calculados (atajos y comparación automática los resuelve la SPA);
  - respuesta `MetricsSummary`: los dos tramos con su duración en días, `sameLength`, los indicadores del periodo
    (`current`), los del periodo de comparación (`previous`, `null` si no tiene datos) y las variaciones (`changes`,
    `null` sin comparación), cada una con su diferencia y, si se juzga, su tendencia `BETTER | WORSE | SAME`;
  - `400` en Problem Details (`VALIDATION_ERROR`) si falta un parámetro, una fecha no es válida, un tramo acaba antes
    de empezar o la zona horaria no es una región IANA; `401` sin sesión.
- Dominio `metrics`: tramo de fechas, indicadores de un periodo (media y proporción redondeadas a un decimal) y la
  comparación con las reglas de juicio.
- Caso de uso `GetMetricsSummary` (query CQRS) y puerto de salida `MetricsRepository`.
- Adaptador PostgreSQL con consultas de agregación (QueryDSL) filtradas por propietario.
- `MetricsController` en `api-rest` y test de integración en `boot`.

## Capabilities

### New Capabilities
- `metrics`: resumen de los indicadores de un periodo comparados con otro periodo del propietario autenticado.

### Modified Capabilities
<!-- Ninguna: no cambia el comportamiento de entradas ni de clases. -->

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (tag, path y esquemas), `v1/services/metrics/metrics-summary.yml` y
  `v1/components/metrics/components.yml`. La SPA lo sincroniza con `npm run api:sync`.
- `domain` (paquete nuevo `metrics`), `application` (query `getmetricssummary` y puerto `ports/output/metrics`),
  `infrastructure/lessoner-postgresql` (adaptador nuevo), `api-rest` (controlador y mapper) y `boot` (IT).
- Sin migraciones: bastan los índices existentes `ix_entry_owner_occurred_at`, `ix_entry_class_session_occurred_at`
  e `ix_class_session_owner_finished_started_at`.

## Fuera de alcance

- La gráfica de evolución en el tiempo ([#68](https://github.com/reinalx/mic-lessoner/issues/68)).
- El desglose por tipo de error o etiqueta ([#71](https://github.com/reinalx/mic-lessoner/issues/71)).
- Exportar los datos.
- Calcular en el servidor los atajos (semana, mes, 3 meses, año) o la comparación automática: los resuelve la SPA y
  el servidor recibe siempre los dos tramos explícitos.
