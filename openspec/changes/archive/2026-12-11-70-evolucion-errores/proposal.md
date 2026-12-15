## Why

La historia [reinalx/mic-lessoner#68](https://github.com/reinalx/mic-lessoner/issues/68) pide ver cómo evolucionan los
errores semana a semana o mes a mes y una conclusión de si la tendencia va a mejor. El backend solo tiene el resumen de
un periodo (`GET /api/metrics/summary`, change `67-resumen-periodo`). Esta subtarea,
[reinalx/mic-lessoner#70](https://github.com/reinalx/mic-lessoner/issues/70), añade la serie de la evolución y la
tendencia, y publica el contrato que consume la `[FE]` [reinalx/spa-lessoner#22](https://github.com/reinalx/spa-lessoner/issues/22).

Sigue la propuesta funcional acordada en #68 (comentario `<!-- functional-brief: 68 -->`, versión v2), sus criterios de
aceptación y las decisiones del diseño aprobado en [#69](https://github.com/reinalx/mic-lessoner/issues/69)
(`<!-- design: 69 -->`):

- la evolución es una sección de Métricas que sigue el periodo elegido arriba: por semanas (12 como mucho) o por meses
  (12 como mucho), desde la primera clase o el primer registro, y marca el periodo elegido;
- cada periodo de la serie trae errores, mejoras, clases terminadas, la media por clase (solo clases terminadas; la
  clase en curso suma en los totales, no en la media) y si está en curso; un periodo sin clases ni registros se
  distingue de uno con cero errores;
- la tendencia compara las últimas 4 semanas con las 4 anteriores (o los últimos 3 meses con los 3 anteriores), con el
  periodo en curso en el bloque reciente; la media de un bloque es la suma de sus errores en clases terminadas entre sus
  clases terminadas; menos de un 10 % de diferencia es «Igual»; media anterior cero → «Igual» si la reciente también es
  cero y «A repasar» si no; sin clases en alguno de los dos bloques no hay veredicto;
- al tocar un periodo se compara con el periodo anterior que tuvo clases (añadido en el diseño), con la misma regla.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#22):
  - `GET /api/metrics/evolution?from&to&granularity&timeZone`, los cuatro obligatorios. `from`–`to` es el periodo
    elegido en Métricas (el mismo que se manda al resumen) y `granularity` (`WEEK` | `MONTH`) la decide la SPA, que es
    quien conoce los atajos;
  - respuesta `MetricsEvolution`: `granularity`, `periods` (de más antiguo a más reciente, 12 como mucho, vacío si no
    hay nada apuntado) y `trend`. Cada periodo lleva sus fechas, sus indicadores (el `PeriodMetrics` del resumen), si
    está en curso, si cae en el periodo elegido, a qué bloque de la tendencia pertenece y su comparación con el periodo
    anterior con clases. La tendencia lleva los dos bloques con su media y el veredicto `BETTER | WORSE | SAME` o `null`;
  - `400` en Problem Details (`VALIDATION_ERROR`) si falta un parámetro, una fecha no es válida, `to` es anterior a
    `from`, la granularidad no es `WEEK` ni `MONTH` o la zona no es una región IANA; `401` sin sesión.
- Dominio `metrics`: granularidad (semana de lunes a domingo, mes natural), serie de periodos, regla de tendencia con
  tolerancia del 10 % y composición de la evolución.
- Caso de uso `GetMetricsEvolution` (query CQRS) y una consulta nueva en el puerto `MetricsRepository`: la fecha de la
  primera actividad del propietario.
- Adaptador PostgreSQL: la consulta de primera actividad (QueryDSL); los contadores por periodo reutilizan
  `countBetween`.
- Operación `getMetricsEvolution` en `MetricsController` y test de integración en `boot`.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `metrics`: añade la evolución en el tiempo y la tendencia. La capacidad la crea `67-resumen-periodo`, ya mergeado y
  aún sin archivar; este change solo añade requisitos.

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (path y esquemas), `v1/services/metrics/metrics-evolution.yml` y
  `v1/components/metrics/components.yml`. La SPA lo sincroniza con `npm run api:sync`.
- `domain/metrics`, `application` (query `getmetricsevolution` y `MetricsRepository`),
  `infrastructure/lessoner-postgresql` (`MetricsPostgresqlAdapter`), `api-rest` (`MetricsController` y
  `MetricsRestMapper`) y `boot` (IT).
- Sin migraciones: bastan los índices `ix_entry_owner_occurred_at` e `ix_class_session_owner_finished_started_at`.
- `GET /api/metrics/summary` no cambia.

## Fuera de alcance

- El desglose por tipo de error y el error más común ([#71](https://github.com/reinalx/mic-lessoner/issues/71)).
- Líneas de tendencia calculadas (regresiones), objetivos y exportar los datos.
- Decidir en el servidor la granularidad a partir del atajo: la SPA manda `granularity`.
- Caché o tablas precalculadas de métricas.
