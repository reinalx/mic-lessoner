## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#21)

- [x] 1.1 Crear `v1/components/metrics/components.yml` con `DateRange`, `PeriodMetrics`, `MetricsChanges`,
  `IndicatorChange` y `MetricTrend`, y `MetricsSummary` (design.md §2), con descripciones en inglés de qué cuenta cada
  campo, `minimum: 0` en los contadores y los anulables con `allOf` + `nullable: true`.
- [x] 1.2 Crear `v1/services/metrics/metrics-summary.yml` con `GET` (`tags: [metrics]`, `operationId:
  getMetricsSummary`), los cinco parámetros obligatorios (`from`, `to`, `compareFrom`, `compareTo` como `format: date`;
  `timeZone` con `maxLength: 64` y ejemplo `Europe/Madrid`) y las respuestas `200`, `400`, `401` y `500` de
  `errors/components.yml`. Registrar en `openapi-rest.yml` el tag `metrics`, el path `/metrics/summary` y los esquemas.
  Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera `MetricsApi` y `MetricsSummaryDTO` con `BigDecimal` en los decimales.

## 2. Dominio (`domain/metrics`)

- [x] 2.1 `DateRange` con invariante `from <= to`, `days`, `start(zone)` y `end(zone)`. Verificar con tests: 1–10 dic
  son 10 días; un solo día es 1; `to < from` lanza; `end` es las 00:00 del día siguiente en la zona; día de cambio de
  hora en `Europe/Madrid`.
- [x] 2.2 `PeriodCounts` y `PeriodMetrics.of(counts)`. Verificar con tests: 4 y 0 errores en 2 clases → 2.0; 10 errores
  en 3 clases → 3.3 (y 0,05 se redondea hacia arriba); 0 clases → media `null`; 14 errores y 6 mejoras → 2.3;
  0 mejoras → proporción `null`; `hasData` falso solo con todo a 0.
- [x] 2.3 `Trend`, `IndicatorChange` y `MetricsChanges.between(current, previous, sameLength)`. Verificar con tests los
  escenarios de «Variación de cada indicador» de la spec: media 3.5 frente a 5.0 → `-1.5 BETTER`; igual → `0.0 SAME`;
  errores 20 frente a 14 → `6 WORSE`; con `sameLength` falso → `trend` `null` en errores y no en media ni proporción;
  mejoras y clases siempre sin `trend`; media `null` en uno de los dos → variación `null`.
- [x] 2.4 `MetricsSummary.of(...)`. Verificar con tests: comparación sin datos → `previous` y `changes` `null`;
  `sameLength` según los días de los dos tramos; los tramos se devuelven tal cual.

## 3. Caso de uso (`application`)

- [x] 3.1 Puerto `ports/output/metrics/MetricsRepository.countBetween(ownerId, start, end)`.
- [x] 3.2 `GetMetricsSummaryQuery`, `GetMetricsSummaryUseCase` y `GetMetricsSummaryHandler` (design.md §5). Verificar con
  tests MockK + Instancio: pide los dos tramos con el propietario de `CurrentOwner` y los instantes de `start`/`end` en
  la zona de la query; compone el resumen con los contadores devueltos; comparación vacía → `previous` `null`.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 `MetricsPostgresqlAdapter` con las tres consultas de design.md §6. Verificar con
  `boot/.../persistence/MetricsRepositoryIT`: cuenta errores y mejoras por `occurredAt` en `[start, end)` (bordes
  incluidos y excluidos); incluye la clase en curso y las entradas sin clase en los totales; solo cuenta clases
  terminadas que empiezan en el tramo; suma los errores de esas clases aunque se apuntaran fuera del tramo; ignora las
  eliminadas y los datos de otro propietario. Sin migraciones (índices existentes).

## 5. API REST (`api-rest`)

- [x] 5.1 `MetricsRestMapper` (MapStruct) y `MetricsController` implementando `MetricsApi` (design.md §7). Verificar con
  `MetricsControllerTest`: `200` con el JSON del resumen (decimales como `3.5`, `null` en `previous`, `changes` y
  `trend` cuando toca); `400` con el campo `to`, `compareTo` o `timeZone` según el caso, sin llamar al caso de uso.

## 6. Integración (`boot`)

- [x] 6.1 `boot/.../metrics/MetricsSummaryIT` (`@IntegrationTest`) con los escenarios de la spec: mes a medias frente al
  anterior con todos los indicadores y variaciones; clase en curso en totales y no en la media; límites del día en
  `Europe/Madrid`; comparación vacía; tramos de distinta duración; parámetro que falta, periodo al revés y zona no
  válida → `400 VALIDATION_ERROR`; sin sesión → `401`; datos de otro propietario fuera.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho
  de #67 marcado («Migraciones Flyway» no aplica).
