## Context

Ver proposal.md (Why). Lo que ya existe y condiciona el diseño:

- `Entry` tiene `type` (`ERROR` | `IMPROVEMENT`), `classSessionId` opcional y `occurredAt` (el momento en que se apunta,
  no cambia al mover la entrada de clase). Las eliminadas quedan con `deleted_at` y `EntryDb` las excluye con
  `@SQLRestriction("deleted_at is null")`.
- `ClassSession` tiene `startedAt` y `endedAt` (`null` mientras está en curso).
- Los filtros por fechas de `GET /api/entries` reciben días de calendario más `timeZone` y los convierten a instantes
  con `OccurrencePeriod.of(from, to, zone)` (inicio a las 00:00, fin exclusivo a las 00:00 del día siguiente);
  `regionZone()` valida la zona y `InvalidRequestParameterException(field)` produce el `400 VALIDATION_ERROR` con el
  campo. El listado de clases usa `countFinishedStartedBetween`, que ya agrupa las clases por su `startedAt`.
- Índices disponibles: `ix_entry_owner_occurred_at`, `ix_entry_class_session_occurred_at` e
  `ix_class_session_owner_finished_started_at`.

## Goals / Non-Goals

**Goals:**
- Un único endpoint que devuelva todo lo que pinta la pantalla de #65, con las reglas de juicio en el dominio.
- Consultas de agregación en la base de datos (sin traer entradas a memoria).

**Non-Goals:**
- Calcular atajos de periodo o la comparación automática en el servidor.
- Caché de métricas o tablas precalculadas: el volumen de un único usuario no lo necesita.

## Decisions

### 1. El cliente manda los dos tramos explícitos

`GET /api/metrics/summary?from&to&compareFrom&compareTo&timeZone`, todos obligatorios.

- La SPA ya necesita calcular los tramos para pintarlos antes de pedir datos («1–10 dic frente a 1–10 nov») y para la
  comparación automática de la hoja «Elegir fechas», que se ve mientras se edita. Si el servidor también los
  calculara, la misma regla viviría en dos sitios. El «hoy» del usuario depende de su zona, que solo conoce el cliente.
- Alternativa descartada: `?period=MONTH` y el servidor resuelve los tramos. Obliga a duplicar la lógica en la SPA o a
  pedir los tramos antes de mostrarlos.
- No se validan fechas futuras ni solapes: la SPA ya impide elegir días futuros y un tramo futuro solo da ceros.

### 2. Contrato

```yaml
MetricsSummary:
  required: [period, comparisonPeriod, sameLength, current, previous, changes]
  period:           DateRange            # {from: date, to: date, days: int32 ≥ 1}
  comparisonPeriod: DateRange
  sameLength:       boolean              # period.days == comparisonPeriod.days
  current:          PeriodMetrics
  previous:         PeriodMetrics | null # null si la comparación no tiene entradas ni clases terminadas
  changes:          MetricsChanges | null# null si previous es null

PeriodMetrics:      # todos required
  errors: int32 ≥ 0
  improvements: int32 ≥ 0
  classes: int32 ≥ 0                     # clases terminadas que empezaron en el tramo
  errorsPerClass: number | null          # un decimal; null si classes = 0
  errorsPerImprovement: number | null    # un decimal; null si improvements = 0

MetricsChanges:     # todos required
  errorsPerClass: IndicatorChange | null
  errorsPerImprovement: IndicatorChange | null
  errors: IndicatorChange
  improvements: IndicatorChange
  classes: IndicatorChange

IndicatorChange:    # todos required
  difference: number                     # actual − anterior (entero en los totales)
  trend: MetricTrend | null              # null = no se juzga

MetricTrend: enum [BETTER, WORSE, SAME]
```

- Los anulables con `$ref` se declaran con `allOf: [$ref] + nullable: true`, como el resto del contrato (OpenAPI
  3.0.3). Los decimales van como `type: number` sin `format` (generan `BigDecimal`) para no arrastrar errores de coma
  flotante (`3.5 − 5.0` tiene que ser exactamente `-1.5`).
- El servidor devuelve la tendencia y no solo los valores: las reglas de juicio (qué se juzga, «menos es mejor», no
  juzgar errores con tramos distintos) son reglas de negocio de la historia y viven en el dominio, con sus tests. La SPA
  solo las pinta. Alternativa descartada: que la SPA compare los valores, que reparte las reglas entre dos repos.
- Un único `GET` y no uno por tramo: la pantalla siempre necesita los dos y la comparación depende de ambos.

### 3. Qué entra en cada indicador

- Totales (`errors`, `improvements`): por `occurredAt` dentro del tramo, sin mirar la clase. Así la clase en curso suma
  ya en los totales, como pide la historia.
- `classes` y la media: por clase. Cuentan las clases terminadas cuyo `startedAt` cae en el tramo (el mismo criterio que
  el listado de clases por meses), y en el numerador todos los errores de esas clases, se apuntaran cuando se
  apuntaran. Así «errores por clase» es exactamente la media de las clases que se cuentan, aunque una clase cruce la
  medianoche del último día o se le asigne después una entrada (#75). Alternativa descartada: errores del tramo que
  estén en una clase terminada; en los bordes daría errores de clases que no se cuentan, o al revés.
- Redondeo a un decimal `HALF_UP` en el dominio, y la diferencia sobre los valores redondeados, para que lo que se ve
  («3,5 frente a 5,0 → 1,5 menos») cuadre siempre con el veredicto (nunca «A peor» con dos valores iguales en pantalla).
- «Sin datos de comparación» es `errors + improvements + classes == 0` en ese tramo.

### 4. Dominio (`domain/metrics`, sin Spring)

- `DateRange(from: LocalDate, to: LocalDate)`: invariante `from <= to`; `days` (inclusivo); `start(zone)` y
  `end(zone)` (exclusivo), con la misma conversión que `OccurrencePeriod.of`.
- `PeriodCounts(errors, improvements, finishedClasses, finishedClassErrors)`: lo que devuelve el puerto.
- `PeriodMetrics.of(counts)`: calcula la media y la proporción redondeadas; `hasData`.
- `Trend` (`BETTER`, `WORSE`, `SAME`), `IndicatorChange(difference: BigDecimal, trend: Trend?)` y
  `MetricsChanges.between(current, previous, sameLength)` con las reglas de la spec.
- `MetricsSummary.of(period, comparisonPeriod, currentCounts, previousCounts)`: compone todo y deja `previous` y
  `changes` a `null` sin datos de comparación.

### 5. Aplicación

- Query `ports/input/queries/getmetricssummary/`: `GetMetricsSummaryQuery(period: DateRange, comparisonPeriod:
  DateRange, zone: ZoneId)`, `GetMetricsSummaryUseCase` y `GetMetricsSummaryHandler` (`@Transactional(readOnly =
  true)`), que toma el propietario de `CurrentOwner`, pide los contadores de los dos tramos y devuelve `MetricsSummary`.
- Puerto `ports/output/metrics/MetricsRepository.countBetween(ownerId, start: Instant, end: Instant): PeriodCounts`.
  Un puerto propio de lectura en lugar de estirar `EntryRepository` y `ClassSessionRepository`: agrupa en un sitio las
  agregaciones de métricas que crecerán con #68 y #71.

### 6. Persistencia (`MetricsPostgresqlAdapter`, QueryDSL)

Tres consultas por tramo, todas filtradas por `ownerId`:

1. Totales: `select sum(case type = ERROR), sum(case type = IMPROVEMENT) from EntryDb where occurredAt in [start, end)`.
2. Clases: `count(*)` de `ClassSessionDb` con `endedAt is not null` y `startedAt in [start, end)`.
3. Errores de esas clases: `count(*)` de `EntryDb` de tipo `ERROR` con `classSessionId in (subconsulta de 2)`.

Las tres pasan por `EntryDb`/`ClassSessionDb`, así que las eliminadas quedan fuera por `@SQLRestriction`. Seis
consultas sencillas por petición, todas sobre índices existentes; no merece la pena una consulta única más difícil de
leer.

### 7. API REST

- Tag `metrics` (genera `MetricsApi`), `operationId: getMetricsSummary`, `security: sessionCookie` (GET, sin CSRF).
  Respuestas: `200 MetricsSummary`, `400 BadRequest`, `401 Unauthorized`, `500 InternalServerError`.
- `MetricsController`: valida con `regionZone(timeZone)` y lanza `InvalidRequestParameterException("to")` o
  `("compareTo")` si un tramo acaba antes de empezar, antes de construir los `DateRange`. Los parámetros que faltan o
  no son fechas los resuelve ya `GlobalExceptionHandler`.
- `MetricsRestMapper` (MapStruct) de `MetricsSummary` a `MetricsSummaryDTO`.

## Risks / Trade-offs

- [Los atajos de fin de mes pueden dar tramos de distinta duración (p. ej. el 31 de marzo, «Mes» compara 31 días con
  los 28 de febrero)] → El servidor no lo trata aparte: aplica la regla general (`sameLength` `false`, el total de
  errores no se juzga). Lo decide la SPA al calcular el tramo; está en su change (`21-resumen-periodo`).
- [Una clase que empieza el último día a las 23:30 suma en ese tramo errores apuntados ya en el siguiente] → Es la
  decisión §3: la media es la de las clases contadas.
- [Seis consultas por petición] → Volumen de un usuario e índices existentes; si #68 lo necesita, se agrupan.
- [Cambio de horario] → `atStartOfDay(zone)` ya resuelve los días de 23 o 25 horas, como en los filtros de entradas.
