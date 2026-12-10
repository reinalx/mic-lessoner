## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#22)

- [x] 1.1 Añadir a `v1/components/metrics/components.yml` `EvolutionGranularity`, `TrendBlock`, `MetricsEvolution`,
  `EvolutionPeriod`, `PeriodComparison`, `EvolutionTrend` y `TrendBlockAverage` (design.md §2), reutilizando
  `DateRange`, `PeriodMetrics` y `MetricTrend`, con descripciones en inglés, `maxItems: 12` en `periods`, `minimum: 0`
  en los contadores y los anulables con `allOf` + `nullable: true`.
- [x] 1.2 Crear `v1/services/metrics/metrics-evolution.yml` con `GET` (`tags: [metrics]`, `operationId:
  getMetricsEvolution`), los cuatro parámetros obligatorios (`from` y `to` como `format: date`, `granularity` como `$ref`
  a `EvolutionGranularity`, `timeZone` con `maxLength: 64` y ejemplo `Europe/Madrid`) y las respuestas `200`, `400`,
  `401` y `500` de `errors/components.yml`. Registrar en `openapi-rest.yml` el path `/metrics/evolution` y los esquemas
  nuevos. Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` añade `getMetricsEvolution` a `MetricsApi` y genera `MetricsEvolutionDTO`
  con `BigDecimal` en los decimales.

## 2. Dominio (`domain/metrics`)

- [x] 2.1 `EvolutionGranularity` con `periodContaining`, `previous` y `blockSize`. Verificar con tests: el jueves 10 dic
  2026 está en la semana 7–13 dic; un lunes y un domingo caen en su propia semana; el 10 dic está en 1–31 dic; la semana
  anterior a 4–10 ene 2027 es 28 dic – 3 ene; el mes anterior a marzo es febrero (28 o 29 días).
- [x] 2.2 `EvolutionPeriods.endingAt(to, granularity)`. Verificar con tests: 12 semanas de 21 sep a 7–13 dic 2026;
  12 meses de enero a diciembre; cruce de año.
- [x] 2.3 `Trend.betweenAverages(current, previous)`. Verificar con tests los escenarios de la spec: 4.3 frente a 5.8 →
  `BETTER`; 4.6 frente a 5.0 → `SAME`; 4.5 frente a 5.0 → `BETTER` (10 % justo); 5.4 frente a 5.0 → `SAME`; 5.5 frente a
  5.0 → `WORSE`; anterior 0 y actual 0 → `SAME`; anterior 0 y actual 1.0 → `WORSE`.
- [x] 2.4 `TrendBlockAverage.of(period, counts)`. Verificar con tests: 13 errores en 4 clases repartidas en dos semanas →
  3.3 (no la media de las medias); sin clases → `null`.
- [x] 2.5 `MetricsEvolution.of(...)` (design.md §4). Verificar con tests: `inProgress` solo en el periodo de hoy;
  `inSelection` en los periodos que tocan la selección; `block` en las 4 últimas y las 4 anteriores semanas (3 y 3 meses);
  tendencia sin veredicto con un bloque sin clases; serie recortada desde la primera actividad, vacía si no hay o es
  posterior; `comparison` con el anterior con clases saltando huecos, `null` en el primero con media y en periodos sin
  media.

## 3. Caso de uso (`application`)

- [x] 3.1 `MetricsRepository.firstActivityAt(ownerId): Instant?`.
- [x] 3.2 `GetMetricsEvolutionQuery`, `GetMetricsEvolutionUseCase` y `GetMetricsEvolutionHandler` (design.md §5).
  Verificar con tests MockK + Instancio (con `Clock` fijo): pide los 12 periodos con el propietario de `CurrentOwner` y
  los instantes de `start`/`end` en la zona de la query; pasa la primera actividad a día en esa zona; compone la
  evolución con los contadores devueltos; sin actividad → `periods` vacío.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 `firstActivityAt` en `MetricsPostgresqlAdapter` (design.md §6). Verificar en
  `boot/.../persistence/MetricsRepositoryIT`: la menor entre la primera entrada y la primera clase (también si la clase
  no tiene entradas o está en curso); ignora las eliminadas y los datos de otro propietario; `null` sin actividad. Sin
  migraciones.

## 5. API REST (`api-rest`)

- [ ] 5.1 `MetricsController.getMetricsEvolution` y `MetricsRestMapper.toDto(evolution)` (design.md §7). Verificar en
  `MetricsControllerTest`: `200` con el JSON de la evolución (decimales como `4.3`, `null` en `block`, `comparison`,
  `difference` y `trend` cuando toca); `400` con el campo `to` o `timeZone`, sin llamar al caso de uso.

## 6. Integración (`boot`)

- [ ] 6.1 `boot/.../metrics/MetricsEvolutionIT` (`@IntegrationTest`; el contexto compartido usa el reloj
  real, así que los datos se crean con fechas relativas a hoy) con los escenarios de la
  spec: 12 semanas con un hueco sin clases, clase terminada sin errores, periodo con registros y sin clases y clase en
  curso; meses desde la primera actividad; tendencia `BETTER` por meses y sin veredicto con un bloque sin clases;
  comparación saltando un periodo sin clases; límite del domingo en `Europe/Madrid`; sin actividad → `periods` vacío;
  granularidad no válida, falta un parámetro, periodo al revés y zona no válida → `400 VALIDATION_ERROR`; sin sesión →
  `401`; datos de otro propietario fuera.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho
  de #70 marcado («Migraciones Flyway» no aplica).
